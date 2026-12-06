package pt.ua.cantinago.orders;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.orders.domain.CourierPayout;
import pt.ua.cantinago.orders.domain.CourierPayoutRepository;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.PayoutPeriod;
import pt.ua.cantinago.orders.domain.PayoutRun;
import pt.ua.cantinago.orders.domain.PayoutRunRepository;

/** US9.3, BR14: weekly or monthly courier payouts. The amounts are computed here; no money is moved. */
@Service
public class PayoutService {

    private final OrderRepository orders;
    private final PayoutRunRepository runs;
    private final CourierPayoutRepository courierPayouts;
    private final Clock clock;

    public PayoutService(OrderRepository orders, PayoutRunRepository runs, CourierPayoutRepository courierPayouts,
            Clock clock) {
        this.orders = orders;
        this.runs = runs;
        this.courierPayouts = courierPayouts;
        this.clock = clock;
    }

    /**
     * Pays every courier the fees and tips of the deliveries they completed in the period and that no
     * earlier payout covered. A period is generated once, and only when it is over.
     */
    @Transactional
    public PayoutRun generate(PayoutPeriod.Kind kind, LocalDate start, long generatedBy) {
        PayoutPeriod period = PayoutPeriod.of(kind, start);
        if (!period.isOverOn(LocalDate.now(clock.withZone(PayoutPeriod.LISBON)))) {
            throw new PeriodNotOverException(period);
        }
        if (runs.existsByKindAndPeriodStart(kind, start)) {
            throw new PeriodAlreadyPaidException(period);
        }
        Map<Long, List<Order>> byCourier = orders.findUnpaidDelivered(period.from(), period.until()).stream()
                .collect(Collectors.groupingBy(Order::getCourierId, TreeMap::new, Collectors.toList()));
        PayoutRun run = PayoutRun.of(period, clock.instant(), generatedBy);
        byCourier.forEach(run::pay);
        runs.saveAndFlush(run);
        for (CourierPayout p : run.getPayouts()) {
            byCourier.get(p.getCourierId()).forEach(o -> o.markPaid(p.getId()));
        }
        return run;
    }

    /** All the runs, newest period first. */
    @Transactional(readOnly = true)
    public List<PayoutRun> runs() {
        return runs.findAllByOrderByPeriodStartDescIdDesc();
    }

    /** The courier's own payouts, newest period first (scenario C5). */
    @Transactional(readOnly = true)
    public List<CourierPayout> mine(long courierId) {
        return courierPayouts.findByCourierIdOrderByRunPeriodStartDescIdDesc(courierId);
    }
}
