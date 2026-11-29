package pt.ua.cantinago.payments.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import pt.ua.cantinago.payments.GatewayResult;

/** A movement of money through the gateway, tied to a rental (or, later, an order). */
@Entity
@Table(name = "charges")
public class Charge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private ChargeType type;

    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    private ChargeStatus status;

    private String gatewayRef;
    private String declineReason;
    private Long rentalId;
    private Long orderId;
    private Instant createdAt;

    protected Charge() {
        // JPA
    }

    public static Charge of(ChargeType type, BigDecimal amount, Long rentalId, Instant at, GatewayResult result) {
        Charge c = new Charge();
        c.type = type;
        c.amount = amount;
        c.rentalId = rentalId;
        c.createdAt = at;
        c.status = result.accepted() ? ChargeStatus.ACCEPTED : ChargeStatus.DECLINED;
        c.gatewayRef = result.gatewayRef();
        c.declineReason = result.reason();
        return c;
    }

    /** A charge tied to a meal order (US3.3). */
    public static Charge ofOrder(ChargeType type, BigDecimal amount, long orderId, Instant at, GatewayResult result) {
        Charge c = of(type, amount, null, at, result);
        c.orderId = orderId;
        return c;
    }

    public Long getOrderId() {
        return orderId;
    }

    public Long getId() {
        return id;
    }

    public ChargeType getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public ChargeStatus getStatus() {
        return status;
    }

    public String getGatewayRef() {
        return gatewayRef;
    }

    public String getDeclineReason() {
        return declineReason;
    }

    public Long getRentalId() {
        return rentalId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
