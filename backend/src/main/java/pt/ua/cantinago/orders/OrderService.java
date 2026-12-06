package pt.ua.cantinago.orders;

import java.security.SecureRandom;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.backoffice.OrderRules;
import pt.ua.cantinago.backoffice.OrderRulesService;
import pt.ua.cantinago.catalog.CatalogService;
import pt.ua.cantinago.catalog.NotStaffOfVendorException;
import pt.ua.cantinago.catalog.domain.Product;
import pt.ua.cantinago.catalog.domain.Vendor;
import pt.ua.cantinago.orders.domain.Building;
import pt.ua.cantinago.orders.domain.BuildingRepository;
import pt.ua.cantinago.orders.domain.DeliveryFee;
import pt.ua.cantinago.orders.domain.DeliveryLocation;
import pt.ua.cantinago.orders.domain.LeadTime;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderLine;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.orders.domain.TopDishes;
import pt.ua.cantinago.orders.domain.ServiceZone;
import pt.ua.cantinago.payments.PaymentService;

/** Placing and paying meal orders (US3.1, US3.2, US3.3, US3.5; BR10, BR13, BR15, BR16). */
@Service
public class OrderService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final OrderRepository orders;
    private final BuildingRepository buildings;
    private final CatalogService catalog;
    private final OrderRulesService rules;
    private final PaymentService payments;
    private final Clock clock;

    public OrderService(OrderRepository orders, BuildingRepository buildings, CatalogService catalog,
            OrderRulesService rules, PaymentService payments, Clock clock) {
        this.orders = orders;
        this.buildings = buildings;
        this.catalog = catalog;
        this.rules = rules;
        this.payments = payments;
        this.clock = clock;
    }

    public record LineRequest(long productId, int quantity) {}

    /** Either a building and room on campus, or an address with its coordinates. */
    public record LocationRequest(Long buildingId, String room, String address, Double latitude, Double longitude) {}

    @Transactional
    public Order place(long customerId, long vendorId, List<LineRequest> lines, LocationRequest where,
            Instant deliverAt) {
        OrderRules r = rules.current();
        Vendor vendor = catalog.vendor(vendorId);
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), CatalogService.LISBON);
        LocalDateTime at = LocalDateTime.ofInstant(deliverAt, CatalogService.LISBON);
        if (!LeadTime.accepts(now, at, r)) {
            throw new OrderRejectedException("The delivery time must be at least " + r.minLeadMinutes()
                    + " minutes from now and no later than the end of the next working day");
        }
        if (!vendor.hours().isOpenAt(at)) {
            throw new OrderRejectedException(vendor.getName() + " does not serve at the requested time");
        }
        if (!vendor.orderHours().isOpenAt(at)) {
            throw new OrderRejectedException(vendor.getName() + " does not take orders for the requested time");
        }
        DeliveryLocation location = locate(where, r);
        List<OrderLine> orderLines = lines.stream().map(l -> line(vendorId, l, at.toLocalDate())).toList();
        return orders.save(new Order(customerId, vendorId, vendor.getName(), orderLines, location, deliverAt,
                clock.instant(), DeliveryFee.of(location, r), deliveryCode(), pickupToken()));
    }

    /** US3.3: pay in the sandbox gateway. Declined: the order stays awaiting payment (402). */
    @Transactional
    public Order pay(long customerId, long orderId, PaymentMethod method) {
        Order o = mine(customerId, orderId);
        if (o.getStatus() != OrderStatus.AWAITING_PAYMENT) {
            throw new IllegalStateException("Order " + orderId + " is already " + o.getStatus());
        }
        payments.chargeOrder(o.getId(), o.total());
        o.markPaid(method);
        return o;
    }

    /** US3.5: the customer follows their own order. */
    @Transactional(readOnly = true)
    public Order mine(long customerId, long orderId) {
        return orders.findById(orderId)
                .filter(o -> o.getCustomerId() == customerId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    @Transactional(readOnly = true)
    public List<Order> myOrders(long customerId) {
        return orders.findByCustomerIdOrderByCreatedAtDesc(customerId);
    }

    /** US4.1: the point of sale's queue (paid, ready, assigned), by pickup time then creation. */
    @Transactional(readOnly = true)
    public List<Order> queue(long staffId, long vendorId) {
        requireStaff(staffId, vendorId);
        return orders.findByVendorIdAndStatusInOrderByDeliverAtAscCreatedAtAsc(vendorId,
                List.of(OrderStatus.PAID, OrderStatus.READY, OrderStatus.ASSIGNED));
    }

    /** US2.2: names of the dishes of a paid order, still to prepare, that sold out meanwhile. */
    @Transactional(readOnly = true)
    public List<String> soldOutIn(Order o) {
        if (o.getStatus() != OrderStatus.PAID) {
            return List.of();
        }
        Set<Long> soldOut = catalog.soldOutProducts(o.getVendorId());
        return o.getLines().stream()
                .filter(l -> soldOut.contains(l.productId()))
                .map(OrderLine::productName)
                .toList();
    }

    /** US4.2: the staff marks an order ready, so couriers can take it. */
    @Transactional
    public Order markReady(long staffId, long orderId) {
        Order o = orders.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        requireStaff(staffId, o.getVendorId());
        o.markReady(clock.instant());
        return o;
    }

    /** SCRUM-60: the customer rates their own delivered order. */
    @Transactional
    public Order rate(long customerId, long orderId, int stars, String comment) {
        Order o = orders.findByIdForUpdate(orderId)
                .filter(x -> x.getCustomerId() == customerId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
        o.rate(stars, comment == null ? "" : comment.strip(), clock.instant());
        return o;
    }

    /**
     * SCRUM-58: the customer tips the courier of their delivered order. The tip is checked before
     * the charge, so a refused tip is never charged; a declined charge leaves no tip (402).
     */
    @Transactional
    public Order tip(long customerId, long orderId, BigDecimal amount) {
        Order o = orders.findByIdForUpdate(orderId)
                .filter(x -> x.getCustomerId() == customerId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
        o.checkTip(amount);
        payments.chargeTip(o.getId(), amount);
        o.tip(amount);
        return o;
    }

    /** US3.4: the customer cancels before preparation; a paid order is refunded. */
    @Transactional
    public Order cancel(long customerId, long orderId) {
        Order o = mine(customerId, orderId);
        if (o.cancel()) {
            payments.refundOrder(o.getId());
        }
        return o;
    }

    /**
     * US4.3: the staff reads the courier's QR; another order's QR is refused and nothing changes.
     * Locked, as the assistance may be cancelling the order at the same moment (SCRUM-62).
     */
    @Transactional
    public Order pickUp(long staffId, long orderId, String token) {
        Order o = orders.findByIdForUpdate(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
        requireStaff(staffId, o.getVendorId());
        o.pickUp(token, clock.instant());
        return o;
    }

    /** SCRUM-64: what was actually bought, so not orders awaiting payment or cancelled. */
    private static final List<OrderStatus> BOUGHT = List.of(OrderStatus.PAID, OrderStatus.READY,
            OrderStatus.ASSIGNED, OrderStatus.PICKED_UP, OrderStatus.DELIVERED);

    private static final int TOP_DISHES = 10;

    /** SCRUM-64 (US11.2): the point of sale's most ordered dishes, for deliveries in the last days. */
    @Transactional(readOnly = true)
    public List<TopDishes.DishCount> topDishes(long staffId, long vendorId, int days) {
        requireStaff(staffId, vendorId);
        Instant now = clock.instant();
        return TopDishes.of(orders.findByVendorIdAndStatusInAndDeliverAtGreaterThanEqualAndDeliverAtLessThan(
                vendorId, BOUGHT, now.minus(Duration.ofDays(days)), now), TOP_DISHES);
    }

    private void requireStaff(long staffId, long vendorId) {
        if (!catalog.vendor(vendorId).hasStaff(staffId)) {
            throw new NotStaffOfVendorException(vendorId);
        }
    }

    /** US8.1 */
    @Transactional(readOnly = true)
    public List<Building> buildings() {
        return buildings.findAllByOrderByName();
    }

    private DeliveryLocation locate(LocationRequest where, OrderRules r) {
        if (where.buildingId() != null) {
            Building b = buildings.findById(where.buildingId())
                    .orElseThrow(() -> new OrderRejectedException("Unknown building " + where.buildingId()));
            if (where.room() == null || !b.hasRoom(where.room())) {
                throw new OrderRejectedException("Room " + where.room() + " is not in " + b.getName());
            }
            return DeliveryLocation.campus(b.getId(), b.getName(), where.room(), b.getLatitude(), b.getLongitude());
        }
        if (where.address() == null || where.address().isBlank() || where.latitude() == null
                || where.longitude() == null) {
            throw new OrderRejectedException("Give a building and room, or an address with its location");
        }
        if (!ServiceZone.contains(r, where.latitude(), where.longitude())) {
            throw new OrderRejectedException("The address is outside the service zone (" + r.serviceRadiusKm()
                    + " km around the campus)");
        }
        return DeliveryLocation.address(where.address(), where.latitude(), where.longitude());
    }

    private OrderLine line(long vendorId, LineRequest l, LocalDate day) {
        if (l.quantity() < 1) {
            throw new OrderRejectedException("Quantities must be at least 1");
        }
        Product p = catalog.product(l.productId());
        if (p.getVendorId() != vendorId) {
            throw new OrderRejectedException(p.getName() + " is not sold at this point of sale");
        }
        if (!p.isServedOn(day)) {
            throw new OrderRejectedException(p.getName() + " is not on the menu of " + day);
        }
        if (p.isSoldOut()) {
            throw new OrderRejectedException(p.getName() + " is sold out");
        }
        return new OrderLine(p.getId(), p.getName(), p.getPrice(), l.quantity());
    }

    private static String deliveryCode() {
        return String.format("%04d", RANDOM.nextInt(10_000));
    }

    private static String pickupToken() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
