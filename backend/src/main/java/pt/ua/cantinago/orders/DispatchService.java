package pt.ua.cantinago.orders;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.backoffice.OrderRules;
import pt.ua.cantinago.backoffice.OrderRulesService;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.orders.domain.BatteryRange;
import pt.ua.cantinago.orders.domain.CourierAvailability;
import pt.ua.cantinago.orders.domain.CourierAvailabilityRepository;
import pt.ua.cantinago.orders.domain.GeoPoint;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.orders.domain.Proposal;
import pt.ua.cantinago.orders.domain.ProposalRepository;
import pt.ua.cantinago.orders.domain.ProposalStatus;
import pt.ua.cantinago.orders.domain.TripGroup;

/**
 * Matching ready orders with available couriers (US6.1, US5.1, US6.3; BR8, BR17, BR18) and delivering them (US3.7,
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
    private final VendorPositions vendors;
    private final Clock clock;

    public DispatchService(OrderRepository orders, ProposalRepository proposals, CourierBikes bikes,
            OrderRulesService rules, CourierAvailabilityRepository availability, VendorPositions vendors,
            Clock clock) {
        this.orders = orders;
        this.proposals = proposals;
        this.bikes = bikes;
        this.rules = rules;
        this.availability = availability;
        this.vendors = vendors;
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

    /**
     * Ready orders neither proposed to anyone nor refused by this courier that the e-bike's battery can
     * finish (BR18). Those that go in one trip with an order the courier has still to pick up come first
     * (US6.2); then soonest delivery, nearest point of sale, oldest (US6.3).
     */
    private Stream<Order> openTo(long courierId, List<Proposal> active) {
        Optional<CourierBikes.BikeInUse> bike = bikes.bikeInUse(courierId);
        if (bike.isEmpty()) {
            return Stream.empty();
        }
        OrderRules r = rules.current();
        GeoPoint centre = new GeoPoint(r.campusLatitude(), r.campusLongitude());
        GeoPoint from = position(courierId, bike.get(), centre);
        Map<Long, GeoPoint> shops = vendors.all();
        Set<Long> taken = active.stream().map(Proposal::getOrderId).collect(Collectors.toSet());
        List<Order> toPickUp = toPickUp(courierId);
        return orders.findByStatusOrderByDeliverAtAscCreatedAtAsc(OrderStatus.READY).stream()
                .filter(o -> !taken.contains(o.getId()))
                .filter(o -> o.getCustomerId() != courierId) // BR19: never their own order
                .filter(o -> !proposals.existsByOrderIdAndCourierIdAndStatus(o.getId(), courierId, ProposalStatus.REFUSED))
                .map(o -> {
                    GeoPoint shop = shops.getOrDefault(o.getVendorId(), centre);
                    GeoPoint to = new GeoPoint(o.getLocation().getLatitude(), o.getLocation().getLongitude());
                    double toShop = metres(from.distanceKm(shop));
                    boolean grouped = toPickUp.stream().anyMatch(h -> TripGroup.sameTrip(h, o));
                    return new Candidate(o, toShop, metres(toShop + shop.distanceKm(to)), grouped);
                })
                .filter(c -> BatteryRange.canComplete(bike.get().battery(), c.tripKm(), r.kmPerBatteryPercent(),
                        r.rangeMarginPercent()))
                .sorted(Comparator.comparing((Candidate c) -> !c.grouped())
                        .thenComparing(c -> c.order().getDeliverAt())
                        .thenComparingDouble(Candidate::toShopKm)
                        .thenComparing(c -> c.order().getCreatedAt()))
                .map(Candidate::order);
    }

    /**
     * The bike's last known position; a delivery made since then is a better guess, as telemetry may carry
     * no position. Unknown positions count as the campus centre.
     */
    private GeoPoint position(long courierId, CourierBikes.BikeInUse bike, GeoPoint centre) {
        Optional<Order> last = orders.findFirstByCourierIdAndStatusOrderByDeliveredAtDesc(courierId, OrderStatus.DELIVERED);
        if (last.isPresent() && last.get().getDeliveredAt() != null
                && (bike.positionAt() == null || last.get().getDeliveredAt().isAfter(bike.positionAt()))) {
            return new GeoPoint(last.get().getLocation().getLatitude(), last.get().getLocation().getLongitude());
        }
        if (bike.latitude() == null || bike.longitude() == null) {
            return centre;
        }
        return new GeoPoint(bike.latitude(), bike.longitude());
    }

    /** Distances to the metre, so that BR18 boundaries are not decided by floating-point noise. */
    private static double metres(double km) {
        return Math.round(km * 1000) / 1000.0;
    }

    private record Candidate(Order order, double toShopKm, double tripKm, boolean grouped) {}

    /** SCRUM-48: the courier's accepted orders not yet picked up, which a new order can join. */
    private List<Order> toPickUp(long courierId) {
        return orders.findByCourierIdAndStatusInOrderByDeliverAt(courierId, CARRYING).stream()
                .filter(o -> o.getStatus() == OrderStatus.ASSIGNED)
                .toList();
    }

    /** SCRUM-48: the accepted order, still to pick up, that {@code order} would go with in one trip. */
    @Transactional(readOnly = true)
    public Optional<Long> groupedWith(long courierId, Order order) {
        return toPickUp(courierId).stream()
                .filter(h -> TripGroup.sameTrip(h, order))
                .map(Order::getId)
                .findFirst();
    }

    /**
     * US6.1: accept within the time limit (BR17), with a bike in use and room on it (BR8), never one's own
     * order (BR19).
     */
    @Transactional
    public Order accept(long courierId, long orderId) {
        Order o = orders.findByIdForUpdate(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        if (o.getCustomerId() == courierId) {
            throw new CannotTakeOrderException("A courier cannot deliver their own order");
        }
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
