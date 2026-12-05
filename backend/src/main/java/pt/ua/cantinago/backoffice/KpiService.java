package pt.ua.cantinago.backoffice;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US11.1 and US11.3: the service manager's indicators for a month, on the Lisbon calendar. Each
 * module reports its own figures through a source interface; this class only builds the period and
 * the rates, so backoffice depends on none of them.
 */
@Service
public class KpiService {

    static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");

    private final DeliveryStatsSource deliveries;
    private final RentalStatsSource rentals;
    private final RepairStatsSource repairs;
    private final FleetStatsSource fleet;
    private final Clock clock;

    public KpiService(DeliveryStatsSource deliveries, RentalStatsSource rentals, RepairStatsSource repairs,
            FleetStatsSource fleet, Clock clock) {
        this.deliveries = deliveries;
        this.rentals = rentals;
        this.repairs = repairs;
        this.fleet = fleet;
        this.clock = clock;
    }

    /** The indicators for {@code month} (the current one when null), up to now for the current month. */
    @Transactional(readOnly = true)
    public Kpis kpis(YearMonth month) {
        Instant now = clock.instant();
        YearMonth current = YearMonth.from(now.atZone(LISBON));
        YearMonth m = month == null ? current : month;
        if (m.isAfter(current)) {
            throw new FutureMonthException(m);
        }
        Instant from = m.atDay(1).atStartOfDay(LISBON).toInstant();
        Instant monthEnd = m.plusMonths(1).atDay(1).atStartOfDay(LISBON).toInstant();
        Instant to = now.isBefore(monthEnd) ? now : monthEnd;

        DeliveryStats d = deliveries.deliveryStats(from, to);
        RentalStats r = rentals.rentalStats(from, to, LISBON);
        RepairStats t = repairs.repairStats(from, to);
        FleetStats f = fleet.fleetStats();

        double periodMinutes = Duration.between(from, to).toSeconds() / 60.0;
        Kpis.Service service = new Kpis.Service(d.deliveries(), d.averageDeliveryMinutes(), d.ordersCreated(),
                d.cancelled(), rate(d.cancelled(), d.ordersCreated()));
        Kpis.Fleet fleetKpis = new Kpis.Fleet(f.ebikes(), f.availableNow(), rate(f.availableNow(), f.ebikes()),
                rate(r.minutesInUse(), f.ebikes() * periodMinutes),
                r.rentals(), r.perDay(),
                t.ticketsClosed(), t.ticketsWithinSla(), rate(t.ticketsWithinSla(), t.ticketsClosed()),
                t.averageRepairMinutes(), t.maxRepairMinutes(), t.lateTickets());
        return new Kpis(m, from, to, service, fleetKpis);
    }

    private static Double rate(double part, double whole) {
        return whole > 0 ? part / whole : null;
    }
}
