package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.orders.domain.CourierPayout;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.orders.domain.PayoutPeriod;
import pt.ua.cantinago.orders.domain.PayoutRun;
import pt.ua.cantinago.orders.domain.PayoutRunRepository;

/** US9.3, BR14: one payout per courier with 100 % of fees and tips, once per period. */
class PayoutServiceTest {

    private static final long TIAGO = 6L;
    private static final long RITA = 9L;
    private static final long MARTA = 3L;
    private static final LocalDate NOVEMBER = LocalDate.parse("2026-11-01");
    private static final Instant DEC_5 = Instant.parse("2026-12-05T10:00:00Z");

    private final OrderRepository orders = mock(OrderRepository.class);
    private final PayoutRunRepository runs = mock(PayoutRunRepository.class);
    private final pt.ua.cantinago.orders.domain.CourierPayoutRepository courierPayouts =
            mock(pt.ua.cantinago.orders.domain.CourierPayoutRepository.class);
    private PayoutService service;
    private final AtomicLong ids = new AtomicLong(500);

    @BeforeEach
    void setUp() {
        service = new PayoutService(orders, runs, courierPayouts, Clock.fixed(DEC_5, ZoneOffset.UTC));
        when(runs.saveAndFlush(any())).thenAnswer(inv -> {
            PayoutRun run = inv.getArgument(0);
            ReflectionTestUtils.setField(run, "id", 1L);
            run.getPayouts().forEach(p -> ReflectionTestUtils.setField(p, "id", ids.incrementAndGet()));
            return run;
        });
    }

    private static Order delivered(long courierId, String fee, String tip, String at) {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        ReflectionTestUtils.setField(o, "courierId", courierId);
        ReflectionTestUtils.setField(o, "deliveryFee", new BigDecimal(fee));
        ReflectionTestUtils.setField(o, "tip", new BigDecimal(tip));
        ReflectionTestUtils.setField(o, "deliveredAt", Instant.parse(at));
        return o;
    }

    @Test
    void br14OnePayoutPerCourierWithAllFeesAndTips() {
        Order a = delivered(TIAGO, "1.50", "0.50", "2026-11-03T12:30:00Z");
        Order b = delivered(TIAGO, "2.50", "0.00", "2026-11-20T13:00:00Z");
        Order c = delivered(RITA, "1.50", "1.00", "2026-11-10T12:00:00Z");
        when(orders.findUnpaidDelivered(any(), any())).thenReturn(List.of(c, a, b));

        PayoutRun run = service.generate(PayoutPeriod.Kind.MONTH, NOVEMBER, MARTA);

        assertThat(run.getPayouts()).extracting(CourierPayout::getCourierId).containsExactly(TIAGO, RITA);
        CourierPayout tiago = run.getPayouts().get(0);
        assertThat(tiago.getDeliveries()).isEqualTo(2);
        assertThat(tiago.getFees()).isEqualByComparingTo("4.00");
        assertThat(tiago.getTips()).isEqualByComparingTo("0.50");
        assertThat(tiago.getTotal()).isEqualByComparingTo("4.50");
        assertThat(run.getPayouts().get(1).getTotal()).isEqualByComparingTo("2.50");
        assertThat(run.total()).isEqualByComparingTo("7.00");
        assertThat(run.getGeneratedAt()).isEqualTo(DEC_5);
        assertThat(run.getGeneratedBy()).isEqualTo(MARTA);
    }

    /** Each delivery remembers the payout that paid it, so an overlapping week or month cannot pay it again. */
    @Test
    void everyDeliveryIsMarkedWithItsPayout() {
        Order a = delivered(TIAGO, "1.50", "0.50", "2026-11-03T12:30:00Z");
        Order c = delivered(RITA, "1.50", "1.00", "2026-11-10T12:00:00Z");
        when(orders.findUnpaidDelivered(any(), any())).thenReturn(List.of(a, c));

        PayoutRun run = service.generate(PayoutPeriod.Kind.MONTH, NOVEMBER, MARTA);

        assertThat(a.getPayoutId()).isEqualTo(run.getPayouts().get(0).getId());
        assertThat(c.getPayoutId()).isEqualTo(run.getPayouts().get(1).getId());
    }

    @Test
    void onlyDeliveriesInsideThePeriodInLisbonDays() {
        when(orders.findUnpaidDelivered(any(), any())).thenReturn(List.of());

        service.generate(PayoutPeriod.Kind.WEEK, LocalDate.parse("2026-11-23"), MARTA);

        verify(orders).findUnpaidDelivered(Instant.parse("2026-11-23T00:00:00Z"), Instant.parse("2026-11-30T00:00:00Z"));
    }

    @Test
    void aPeriodWithoutDeliveriesIsStillRecorded() {
        when(orders.findUnpaidDelivered(any(), any())).thenReturn(List.of());

        PayoutRun run = service.generate(PayoutPeriod.Kind.WEEK, LocalDate.parse("2026-11-23"), MARTA);

        assertThat(run.getPayouts()).isEmpty();
        verify(runs).saveAndFlush(run);
    }

    /** The week of 30 Nov – 6 Dec is not over on 5 Dec. */
    @Test
    void aPeriodNotOverIsRefused() {
        assertThatThrownBy(() -> service.generate(PayoutPeriod.Kind.WEEK, LocalDate.parse("2026-11-30"), MARTA))
                .isInstanceOf(PeriodNotOverException.class);
        assertThatThrownBy(() -> service.generate(PayoutPeriod.Kind.MONTH, LocalDate.parse("2026-12-01"), MARTA))
                .isInstanceOf(PeriodNotOverException.class);
        verify(runs, never()).saveAndFlush(any());
    }

    @Test
    void aPeriodIsGeneratedOnlyOnce() {
        when(runs.existsByKindAndPeriodStart(PayoutPeriod.Kind.MONTH, NOVEMBER)).thenReturn(true);

        assertThatThrownBy(() -> service.generate(PayoutPeriod.Kind.MONTH, NOVEMBER, MARTA))
                .isInstanceOf(PeriodAlreadyPaidException.class);
        verify(runs, never()).saveAndFlush(any());
    }

    @Test
    void aCourierSeesTheirOwnPayouts() {
        when(orders.findUnpaidDelivered(any(), any())).thenReturn(List.of(delivered(TIAGO, "1.50", "0.50", "2026-11-03T12:30:00Z")));
        CourierPayout tiagos = service.generate(PayoutPeriod.Kind.MONTH, NOVEMBER, MARTA).getPayouts().get(0);
        when(courierPayouts.findByCourierIdOrderByRunPeriodStartDescIdDesc(TIAGO)).thenReturn(List.of(tiagos));

        assertThat(service.mine(TIAGO)).containsExactly(tiagos);
        assertThat(service.mine(RITA)).isEmpty();
    }

    /** Review fix: in summer Lisbon is UTC+1, so the week starts at 23:00 UTC the day before. */
    @Test
    void summerBoundsAreLisbonMidnights() {
        when(orders.findUnpaidDelivered(any(), any())).thenReturn(List.of());

        service.generate(PayoutPeriod.Kind.WEEK, LocalDate.parse("2026-07-06"), MARTA);

        verify(orders).findUnpaidDelivered(Instant.parse("2026-07-05T23:00:00Z"), Instant.parse("2026-07-12T23:00:00Z"));
    }
}
