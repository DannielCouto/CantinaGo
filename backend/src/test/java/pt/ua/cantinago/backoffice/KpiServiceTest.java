package pt.ua.cantinago.backoffice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** US11.1 and US11.3: the month's period and the rates built from what each module reports. */
class KpiServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T18:00:00Z");
    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");

    private DeliveryStats delivery = new DeliveryStats(0, null, 0, 0);
    private RentalStats rental = new RentalStats(0, 0, List.of());
    private RepairStats repair = new RepairStats(0, 0, null, null, List.of());
    private FleetStats fleet = new FleetStats(0, 0);
    private final List<Object> asked = new ArrayList<>();

    private KpiService service() {
        DeliveryStatsSource deliveries = (from, to) -> {
            asked.add(List.of("delivery", from, to));
            return delivery;
        };
        RentalStatsSource rentals = (from, to, zone) -> {
            asked.add(List.of("rental", from, to, zone));
            return rental;
        };
        RepairStatsSource repairs = (from, to) -> {
            asked.add(List.of("repair", from, to));
            return repair;
        };
        return new KpiService(deliveries, rentals, repairs, () -> fleet, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void currentMonthEndsNow() {
        Kpis k = service().kpis(null);

        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        assertThat(k.month()).isEqualTo(YearMonth.of(2026, 12));
        assertThat(k.from()).isEqualTo(from);
        assertThat(k.to()).isEqualTo(NOW);
        assertThat(asked).containsExactlyInAnyOrder(
                List.of("delivery", from, NOW), List.of("rental", from, NOW, LISBON), List.of("repair", from, NOW));
    }

    @Test
    void pastMonthCoversTheWholeMonth() {
        Kpis k = service().kpis(YearMonth.of(2026, 11));

        assertThat(k.from()).isEqualTo(Instant.parse("2026-11-01T00:00:00Z"));
        assertThat(k.to()).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
    }

    @Test
    void summerMonthStartsAtLisbonMidnight() {
        Kpis k = service().kpis(YearMonth.of(2026, 7));

        assertThat(k.from()).isEqualTo(Instant.parse("2026-06-30T23:00:00Z"));
        assertThat(k.to()).isEqualTo(Instant.parse("2026-07-31T23:00:00Z"));
    }

    @Test
    void futureMonthIsRefused() {
        assertThatThrownBy(() -> service().kpis(YearMonth.of(2027, 1))).isInstanceOf(FutureMonthException.class);
    }

    @Test
    void ratesAreComputed() {
        List<DailyCount> perDay = List.of(new DailyCount(LocalDate.of(2026, 11, 2), 3));
        List<LateTicket> late = List.of(new LateTicket(7, "EB-07", "CRITICAL", NOW, NOW, NOW));
        delivery = new DeliveryStats(2, 15.0, 4, 1);
        rental = new RentalStats(3, 600, perDay);
        repair = new RepairStats(4, 3, 120.0, 300L, late);
        fleet = new FleetStats(10, 8);

        Kpis k = service().kpis(YearMonth.of(2026, 11));

        assertThat(k.service()).isEqualTo(new Kpis.Service(2, 15.0, 4, 1, 0.25));
        assertThat(k.fleet().slaCompliance()).isEqualTo(0.75);
        assertThat(k.fleet().availabilityNow()).isEqualTo(0.8);
        assertThat(k.fleet().utilisation()).isCloseTo(600.0 / (10 * 43_200), within(1e-9));
        assertThat(k.fleet().ebikes()).isEqualTo(10);
        assertThat(k.fleet().availableNow()).isEqualTo(8);
        assertThat(k.fleet().rentals()).isEqualTo(3);
        assertThat(k.fleet().rentalsPerDay()).isEqualTo(perDay);
        assertThat(k.fleet().ticketsClosed()).isEqualTo(4);
        assertThat(k.fleet().ticketsWithinSla()).isEqualTo(3);
        assertThat(k.fleet().averageRepairMinutes()).isEqualTo(120.0);
        assertThat(k.fleet().maxRepairMinutes()).isEqualTo(300L);
        assertThat(k.fleet().lateTickets()).isEqualTo(late);
    }

    @Test
    void emptyMonthHasNullRates() {
        Kpis k = service().kpis(YearMonth.of(2026, 11));

        assertThat(k.service().cancellationRate()).isNull();
        assertThat(k.service().averageDeliveryMinutes()).isNull();
        assertThat(k.fleet().slaCompliance()).isNull();
        assertThat(k.fleet().availabilityNow()).isNull();
        assertThat(k.fleet().utilisation()).isNull();
        assertThat(k.fleet().averageRepairMinutes()).isNull();
    }

    @Test
    void firstInstantOfTheMonthHasNoPeriodToMeasure() {
        Clock atStart = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC);
        fleet = new FleetStats(10, 10);
        KpiService s = new KpiService((f, t) -> delivery, (f, t, z) -> rental, (f, t) -> repair, () -> fleet, atStart);

        Kpis k = s.kpis(null);

        assertThat(k.fleet().utilisation()).isNull();
        assertThat(k.fleet().availabilityNow()).isEqualTo(1.0);
    }
}
