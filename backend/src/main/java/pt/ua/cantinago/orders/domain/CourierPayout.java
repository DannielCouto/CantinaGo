package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.List;

/** US9.3, BR14: what one courier is paid for one period. */
@Entity
@Table(name = "courier_payouts")
public class CourierPayout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "run_id")
    private PayoutRun run;

    private long courierId;
    private int deliveries;
    private BigDecimal fees;
    private BigDecimal tips;
    private BigDecimal total;

    protected CourierPayout() {
        // JPA
    }

    static CourierPayout of(PayoutRun run, long courierId, List<Order> delivered) {
        if (delivered.isEmpty()) {
            throw new IllegalArgumentException("a payout covers at least one delivery");
        }
        CourierPayout p = new CourierPayout();
        p.run = run;
        p.courierId = courierId;
        p.deliveries = delivered.size();
        p.fees = delivered.stream().map(Order::getDeliveryFee).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        p.tips = delivered.stream().map(Order::getTip).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        p.total = delivered.stream().map(Order::courierEarning).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        return p;
    }

    public Long getId() {
        return id;
    }

    public PayoutRun getRun() {
        return run;
    }

    public long getCourierId() {
        return courierId;
    }

    public int getDeliveries() {
        return deliveries;
    }

    public BigDecimal getFees() {
        return fees;
    }

    public BigDecimal getTips() {
        return tips;
    }

    public BigDecimal getTotal() {
        return total;
    }
}
