package pt.ua.cantinago.orders.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** US9.3: the payouts generated for one week or month, one per courier with deliveries in it. */
@Entity
@Table(name = "payout_runs")
public class PayoutRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "period_kind")
    private PayoutPeriod.Kind kind;

    private LocalDate periodStart;
    private LocalDate periodEnd;
    private Instant generatedAt;
    private long generatedBy;

    @OneToMany(mappedBy = "run", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<CourierPayout> payouts = new ArrayList<>();

    protected PayoutRun() {
        // JPA
    }

    public static PayoutRun of(PayoutPeriod period, Instant at, long by) {
        PayoutRun run = new PayoutRun();
        run.kind = period.kind();
        run.periodStart = period.start();
        run.periodEnd = period.end();
        run.generatedAt = at;
        run.generatedBy = by;
        return run;
    }

    /** BR14: the courier gets 100 % of the fee and the tip of each delivery. */
    public CourierPayout pay(long courierId, List<Order> delivered) {
        CourierPayout p = CourierPayout.of(this, courierId, delivered);
        payouts.add(p);
        return p;
    }

    public BigDecimal total() {
        return payouts.stream().map(CourierPayout::getTotal).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    public Long getId() {
        return id;
    }

    public PayoutPeriod getPeriod() {
        return new PayoutPeriod(kind, periodStart, periodEnd);
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public long getGeneratedBy() {
        return generatedBy;
    }

    public List<CourierPayout> getPayouts() {
        return payouts;
    }
}
