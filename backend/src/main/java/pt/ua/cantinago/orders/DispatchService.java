package pt.ua.cantinago.orders;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.backoffice.OrderRules;
import pt.ua.cantinago.backoffice.OrderRulesService;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.orders.domain.CourierAvailability;
import pt.ua.cantinago.orders.domain.CourierAvailabilityRepository;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.orders.domain.Proposal;
import pt.ua.cantinago.orders.domain.ProposalRepository;
import pt.ua.cantinago.orders.domain.ProposalStatus;

/**
 * Matching ready orders with available couriers (US6.1, US5.1; BR8, BR17) and delivering them (US3.7,
 * US9.1).
 */
@Service
public class DispatchService {

    private static final List<OrderStatus> CARRYING = List.of(OrderStatus.ASSIGNED, OrderStatus.PICKED_UP);

    private final OrderRepository orders;
    private final ProposalRepository proposals;
    private final CourierBikes bikes;
    private final OrderRulesService rules;
    private final CourierAvailabilityRepository availability;
    private final Clock clock;

    public DispatchService(OrderRepository orders, ProposalRepository proposals, CourierBikes bikes,
            OrderRulesService rules, CourierAvailabilityRepository availability, Clock clock) {
        this.orders = orders;
        this.proposals = proposals;
        this.bikes = bikes;
        this.rules = rules;
        this.availability = availability;
        this.clock = clock;
    }

    /** SCRUM-44: a courier who never switched on is unavailable. */
    @Transactional(readOnly = true)
    public CourierAvailability availability(long courierId) {
        return availability.findById(courierId).orElseGet(() -> CourierAvailability.never(courierId));
    }

    /**
     * SCRUM-44: switching off withdraws the order proposed to the courier, so it goes to someone else at
     * once; the orders they already accepted stay theirs to deliver.
     */
    @Transactional
    public CourierAvailability setAvailable(long courierId, boolean on) {
        CourierAvailability a = availability.findByIdForUpdate(courierId)
                .orElseGet(() -> CourierAvailability.never(courierId));
        a.switchTo(on, clock.instant());
        if (!on) {
            proposals.findFirstByCourierIdAndStatus(courierId, ProposalStatus.ACTIVE).ifPresent(Proposal::withdraw);
        }
        return availability.save(a);
    }

    private boolean isAvailable(long courierId) {
        return availability(courierId).isAvailable();
    }

    /**
     * Reads availability with the row locked, so offering, accepting and switching off for one courier run
     * one after the other: a switch-off waits for an offer being made and then withdraws it.
     */
    private boolean lockedAvailable(long courierId) {
        return availability.findByIdForUpdate(courierId).map(CourierAvailability::isAvailable).orElse(false);
    }

    /**
     * Proposes the next ready order to the courier, for the BR17 time limit. Orders proposed to
     * someone else (and not yet expired) or refused by this courier are skipped.
     */
    @Transactional
    public Optional<Proposal> offer(long courierId) {
        requireBike(courierId);
        if (!lockedAvailable(courierId)) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        List<Proposal> active = proposals.findByStatus(ProposalStatus.ACTIVE).stream()
                .filter(p -> !p.expireIfDue(now))
                .toList();
        Optional<Proposal> mine = active.stream().filter(p -> p.getCourierId() == courierId).findFirst();
        if (mine.isPresent()) {
            return mine;
        }
        Duration limit = Duration.ofSeconds(rules.current().acceptSeconds());
        return openTo(courierId, active)
                .findFirst()
                .map(o -> proposals.save(Proposal.of(o.getId(), courierId, now, limit)));
    }

    /**
     * US4.2: how many ready orders the courier could be offered, so they are told without one being
     * proposed (and held for the BR17 time limit). None without a bike in use (BR8) or while unavailable
     * (US5.1).
     */
    @Transactional(readOnly = true)
    public int waiting(long courierId) {
        if (bikes.typeInUse(courierId).isEmpty() || !isAvailable(courierId)) {
            return 0;
        }
        Instant now = clock.instant();
        List<Proposal> active = proposals.findByStatus(ProposalStatus.ACTIVE).stream()
                .filter(p -> !p.isExpiredAt(now))
                .toList();
        return (int) openTo(courierId, active).count();
    }

    /** Ready orders, soonest first, neither proposed to anyone nor refused by this courier. */
    private Stream<Order> openTo(long courierId, List<Proposal> active) {
        Set<Long> taken = active.stream().map(Proposal::getOrderId).collect(Collectors.toSet());
        return orders.findByStatusOrderByDeliverAtAscCreatedAtAsc(OrderStatus.READY).stream()
                .filter(o -> !taken.contains(o.getId()))
                .filter(o -> !proposals.existsByOrderIdAndCourierIdAndStatus(o.getId(), courierId, ProposalStatus.REFUSED));
    }

    /** US6.1: accept within the time limit (BR17), with a bike in use and room on it (BR8). */
    @Transactional
    public Order accept(long courierId, long orderId) {
        Order o = orders.findByIdForUpdate(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        Proposal p = proposals.findFirstByOrderIdAndCourierIdAndStatus(orderId, courierId, ProposalStatus.ACTIVE)
                .orElseThrow(() -> new CannotTakeOrderException("Order " + orderId + " is not proposed to you"));
        if (p.expireIfDue(clock.instant())) {
            throw new CannotTakeOrderException("The proposal for order " + orderId + " has expired");
        }
        EBikeType type = requireBike(courierId);
        if (!lockedAvailable(courierId)) {
            throw new CannotTakeOrderException("Switch \"disponível\" on to take orders");
        }
        OrderRules r = rules.current();
        int max = type == EBikeType.CARGO ? r.maxOrdersCargoBike() : r.maxOrdersNormalBike();
        if (orders.countByCourierIdAndStatusIn(courierId, CARRYING) >= max) {
            throw new CannotTakeOrderException("A " + type.name().toLowerCase() + " e-bike carries at most " + max
                    + " orders at once");
        }
        o.assign(courierId, clock.instant());
        p.accept();
        return o;
    }

    /** US6.1: refusing frees the order for other couriers. */
    @Transactional
    public void refuse(long courierId, long orderId) {
        proposals.findFirstByOrderIdAndCourierIdAndStatus(orderId, courierId, ProposalStatus.ACTIVE)
                .ifPresent(Proposal::refuse);
    }

    @Transactional(readOnly = true)
    public Order order(long orderId) {
        return orders.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    /** The courier's orders to pick up or deliver. */
    @Transactional(readOnly = true)
    public List<Order> carrying(long courierId) {
        return orders.findByCourierIdAndStatusInOrderByDeliverAt(courierId, CARRYING);
    }

    /** US3.7: the customer's code confirms the delivery. */
    @Transactional
    public Order deliver(long courierId, long orderId, String code) {
        Order o = orders.findByIdForUpdate(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        o.deliver(courierId, code, clock.instant());
        return o;
    }

    /** US9.1 */
    @Transactional(readOnly = true)
    public Earnings earnings(long courierId) {
        return Earnings.of(orders.findByCourierIdAndStatusOrderByDeliveredAtDesc(courierId, OrderStatus.DELIVERED),
                clock.instant());
    }

    private EBikeType requireBike(long courierId) {
        return bikes.typeInUse(courierId)
                .orElseThrow(() -> new CannotTakeOrderException("Unlock an e-bike before taking orders"));
    }
}
