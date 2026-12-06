package pt.ua.cantinago.orders.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import pt.ua.cantinago.orders.PaymentMethod;

/** A meal order from a point of sale to a delivery location (US3.1–US3.5). */
@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long customerId;
    private long vendorId;
    private String vendorName;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_lines", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "position")
    private List<OrderLine> lines = new ArrayList<>();

    @Embedded
    private DeliveryLocation location;

    private Instant deliverAt;
    private Instant createdAt;
    private BigDecimal itemsTotal;
    private BigDecimal deliveryFee;
    private BigDecimal tip;

    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;

    /** US3.7: given by the customer to the courier on delivery. */
    private String deliveryCode;

    /** US4.3: shown by the courier as a QR at pickup. */
    private String pickupToken;

    private Long courierId;
    private Instant readyAt;
    private Instant assignedAt;
    private Instant pickedUpAt;
    private Instant deliveredAt;

    /** US9.3: the payout that paid this delivery; null until paid. */
    private Long payoutId;

    /** SCRUM-62: null unless the courier reported a problem. */
    @Embedded
    private Incident incident;

    /** SCRUM-62: null unless the assistance closed the order. */
    @Embedded
    private Assistance assistance;

    /** SCRUM-60: null until the customer rates the delivery. */
    @Embedded
    private Rating rating;

    protected Order() {
        // JPA
    }

    public Order(long customerId, long vendorId, String vendorName, List<OrderLine> lines, DeliveryLocation location,
            Instant deliverAt, Instant createdAt, BigDecimal deliveryFee, String deliveryCode, String pickupToken) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("an order has at least one product");
        }
        this.customerId = customerId;
        this.vendorId = vendorId;
        this.vendorName = vendorName;
        this.lines = new ArrayList<>(lines);
        this.location = location;
        this.deliverAt = deliverAt;
        this.createdAt = createdAt;
        this.itemsTotal = lines.stream().map(OrderLine::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        this.deliveryFee = deliveryFee;
        this.tip = BigDecimal.ZERO.setScale(2);
        this.deliveryCode = deliveryCode;
        this.pickupToken = pickupToken;
        this.status = OrderStatus.AWAITING_PAYMENT;
    }

    /** What the customer pays: products, delivery fee and tip. */
    public BigDecimal total() {
        return itemsTotal.add(deliveryFee).add(tip);
    }

    /** Lifecycle 3.3: awaiting payment → paid, when the gateway accepts. */
    public void markPaid(PaymentMethod method) {
        require(OrderStatus.AWAITING_PAYMENT);
        paymentMethod = method;
        status = OrderStatus.PAID;
    }

    /** US4.2: paid → ready, when the staff finished preparing it. */
    public void markReady(Instant at) {
        require(OrderStatus.PAID);
        status = OrderStatus.READY;
        readyAt = at;
    }

    /**
     * US3.4: cancelled before preparation starts (awaiting payment or paid).
     *
     * @return true when the order had been paid and must be refunded
     */
    public boolean cancel() {
        if (status != OrderStatus.AWAITING_PAYMENT && status != OrderStatus.PAID) {
            throw new IllegalStateException("Order " + id + " is " + status + " and can no longer be cancelled");
        }
        boolean paid = status == OrderStatus.PAID;
        status = OrderStatus.CANCELLED;
        return paid;
    }

    /** US6.1: ready → assigned to the courier who accepted it. */
    public void assign(long courier, Instant at) {
        require(OrderStatus.READY);
        courierId = courier;
        assignedAt = at;
        status = OrderStatus.ASSIGNED;
    }

    /** US4.3: assigned → picked up, when the staff reads this order's QR from the courier. */
    public void pickUp(String token, Instant at) {
        require(OrderStatus.ASSIGNED);
        if (!pickupToken.equals(token)) {
            throw new WrongCodeException("That QR is not the one of order " + id);
        }
        pickedUpAt = at;
        status = OrderStatus.PICKED_UP;
    }

    /** US3.7: picked up → delivered, with the code the customer gives the courier. */
    public void deliver(long courier, String code, Instant at) {
        require(OrderStatus.PICKED_UP);
        if (courierId == null || courierId != courier) {
            throw new IllegalStateException("Order " + id + " is not assigned to you");
        }
        if (!deliveryCode.equals(code)) {
            throw new WrongCodeException("Wrong delivery code");
        }
        deliveredAt = at;
        status = OrderStatus.DELIVERED;
    }

    /** SCRUM-62: the courier with the order in hand asks the assistance for help. */
    public void reportIncident(long courier, IncidentKind kind, String description, Instant at) {
        requireInHand();
        if (courierId == null || courierId != courier) {
            throw new IllegalStateException("Order " + id + " is not assigned to you");
        }
        if (incident != null) {
            throw new IllegalStateException("Order " + id + " already has a reported incident");
        }
        incident = new Incident(kind, description, at);
    }

    /**
     * SCRUM-50: the manager takes the order back from a courier who can no longer deliver it, before
     * pickup: assigned → ready. A new pickup QR means the first courier's no longer works, and their
     * incident does not follow the order to the next courier.
     */
    public void release(String newPickupToken) {
        require(OrderStatus.ASSIGNED);
        courierId = null;
        assignedAt = null;
        incident = null;
        pickupToken = newPickupToken;
        status = OrderStatus.READY;
    }

    /** SCRUM-62: picked up → delivered without the customer's code. */
    public void confirmByAssistance(long operator, String reason, Instant at) {
        require(OrderStatus.PICKED_UP);
        assistance = new Assistance(operator, reason, at);
        deliveredAt = at;
        status = OrderStatus.DELIVERED;
    }

    /** SCRUM-62: assigned or picked up → cancelled. The order had been paid and must be refunded. */
    public void cancelByAssistance(long operator, String reason, Instant at) {
        requireInHand();
        assistance = new Assistance(operator, reason, at);
        status = OrderStatus.CANCELLED;
    }

    private void requireInHand() {
        if (status != OrderStatus.ASSIGNED && status != OrderStatus.PICKED_UP) {
            throw new IllegalStateException("Order " + id + " is " + status + ", not in a courier's hands");
        }
    }

    /** SCRUM-60: the customer rates a delivered order once, from 1 to 5 stars. */
    public void rate(int stars, String comment, Instant at) {
        require(OrderStatus.DELIVERED);
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("A rating is from 1 to 5 stars");
        }
        if (rating != null) {
            throw new IllegalStateException("Order " + id + " was already rated");
        }
        rating = new Rating(stars, comment, at);
    }

    /** SCRUM-58: lowest and highest tip, in EUR. */
    public static final BigDecimal MIN_TIP = new BigDecimal("0.50");
    public static final BigDecimal MAX_TIP = new BigDecimal("10.00");

    /** SCRUM-58: after the delivery, the customer tips the courier once, from 0.50 to 10.00 EUR. */
    public void tip(BigDecimal amount) {
        checkTip(amount);
        tip = amount.setScale(2);
    }

    /** SCRUM-58: throws if {@link #tip} would refuse this amount, so it is checked before charging. */
    public void checkTip(BigDecimal amount) {
        require(OrderStatus.DELIVERED);
        if (amount.stripTrailingZeros().scale() > 2
                || amount.compareTo(MIN_TIP) < 0 || amount.compareTo(MAX_TIP) > 0) {
            throw new IllegalArgumentException("A tip is from 0.50 to 10.00 EUR, in cents");
        }
        if (tip.signum() > 0) {
            throw new IllegalStateException("Order " + id + " was already tipped");
        }
        if (payoutId != null) {
            throw new IllegalStateException("Order " + id + " was already paid to the courier");
        }
    }

    /** US9.3: a delivery is paid once. */
    public void markPaid(long payout) {
        require(OrderStatus.DELIVERED);
        if (payoutId != null) {
            throw new IllegalStateException("Order " + id + " was already paid by payout " + payoutId);
        }
        payoutId = payout;
    }

    public Long getPayoutId() {
        return payoutId;
    }

    /** BR14: the courier earns the whole fee and tip of a delivered order; nothing otherwise. */
    public BigDecimal courierEarning() {
        return status == OrderStatus.DELIVERED ? deliveryFee.add(tip) : BigDecimal.ZERO.setScale(2);
    }

    private void require(OrderStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Order " + id + " is " + status + ", not " + expected);
        }
    }

    public Long getId() {
        return id;
    }

    public long getCustomerId() {
        return customerId;
    }

    public long getVendorId() {
        return vendorId;
    }

    public String getVendorName() {
        return vendorName;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public List<OrderLine> getLines() {
        return List.copyOf(lines);
    }

    public DeliveryLocation getLocation() {
        return location;
    }

    public Instant getDeliverAt() {
        return deliverAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public BigDecimal getItemsTotal() {
        return itemsTotal;
    }

    public BigDecimal getDeliveryFee() {
        return deliveryFee;
    }

    public BigDecimal getTip() {
        return tip;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public String getDeliveryCode() {
        return deliveryCode;
    }

    public String getPickupToken() {
        return pickupToken;
    }

    public Long getCourierId() {
        return courierId;
    }

    public Instant getReadyAt() {
        return readyAt;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public Instant getPickedUpAt() {
        return pickedUpAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public Incident getIncident() {
        return incident;
    }

    public Assistance getAssistance() {
        return assistance;
    }

    public Rating getRating() {
        return rating;
    }
}
