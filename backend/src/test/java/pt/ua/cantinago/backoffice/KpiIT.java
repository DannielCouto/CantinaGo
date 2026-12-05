package pt.ua.cantinago.backoffice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import pt.ua.cantinago.fleet.domain.EBikeRepository;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.TicketRepository;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.RentalRepository;

/** US11.1 and US11.3: the indicators computed from what is stored in PostgreSQL. */
@SpringBootTest(properties = {"cantinago.mqtt.enabled=false", "cantinago.reservations.expiry-check=3600000"})
@Testcontainers
class KpiIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private KpiService kpis;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrderRepository orders;

    @Autowired
    private RentalRepository rentals;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private EBikeRepository ebikes;

    private KpiTestData data;

    @BeforeEach
    void setUp() {
        data = new KpiTestData(jdbc, orders, rentals, tickets, ebikes);
    }

    @AfterEach
    void cleanUp() {
        data.clear();
    }

    private static Instant at(String iso) {
        return Instant.parse(iso);
    }

    @Test
    void kpisComeFromTheDatabase() {
        data.order(OrderStatus.DELIVERED, at("2026-11-03T09:00:00Z"), at("2026-11-03T12:00:00Z"),
                at("2026-11-03T12:10:00Z"));
        data.order(OrderStatus.DELIVERED, at("2026-11-04T09:00:00Z"), at("2026-11-04T12:00:00Z"),
                at("2026-11-04T12:20:00Z"));
        data.order(OrderStatus.CANCELLED, at("2026-11-05T09:00:00Z"), null, null);
        data.order(OrderStatus.PAID, at("2026-11-06T09:00:00Z"), null, null);
        data.order(OrderStatus.DELIVERED, at("2026-11-30T20:00:00Z"), at("2026-11-30T23:50:00Z"),
                at("2026-12-01T00:05:00Z"));
        data.rental("EB-01", at("2026-11-10T10:00:00Z"), at("2026-11-10T10:30:00Z"));
        data.closedTicket("EB-02", Severity.CRITICAL, at("2026-11-12T10:00:00Z"), at("2026-11-12T14:01:00Z"));

        Kpis k = kpis.kpis(YearMonth.of(2026, 11));

        assertThat(k.service().deliveries()).isEqualTo(2);
        assertThat(k.service().averageDeliveryMinutes()).isEqualTo(15.0);
        assertThat(k.service().ordersCreated()).isEqualTo(5);
        assertThat(k.service().cancelled()).isEqualTo(1);
        assertThat(k.fleet().rentals()).isEqualTo(1);
        assertThat(k.fleet().rentalsPerDay()).hasSize(30);
        assertThat(k.fleet().ticketsClosed()).isEqualTo(1);
        assertThat(k.fleet().slaCompliance()).isEqualTo(0.0);
        assertThat(k.fleet().lateTickets()).extracting(LateTicket::ebikeCode).containsExactly("EB-02");
        assertThat(k.fleet().ebikes()).isPositive();
        assertThat(k.fleet().availableNow()).isLessThan(k.fleet().ebikes());
    }

    @Test
    void usesAreClippedToTheMonthAndCancelledOnesLeftOut() {
        data.rental("EB-01", at("2026-10-31T23:40:00Z"), at("2026-11-01T00:20:00Z"));
        data.rental("EB-02", at("2026-11-10T10:00:00Z"), at("2026-11-10T10:30:00Z"));
        data.cancelledRental("EB-03", at("2026-11-11T10:00:00Z"), at("2026-11-11T12:00:00Z"));
        data.order(OrderStatus.CANCELLED, at("2026-10-31T22:00:00Z"), null, null);

        Kpis k = kpis.kpis(YearMonth.of(2026, 11));

        assertThat(k.fleet().rentals()).isEqualTo(1);
        assertThat(k.fleet().utilisation()).isCloseTo(50.0 / (k.fleet().ebikes() * 43_200.0), within(1e-12));
        assertThat(k.service().cancelled()).isZero();
        assertThat(k.service().ordersCreated()).isZero();
    }

    @Test
    void overlappingUsesAreThoseRunningInsideThePeriodBoundsExcluded() {
        Instant from = at("2026-11-01T00:00:00Z");
        Instant to = at("2026-12-01T00:00:00Z");
        data.rental("EB-01", at("2026-10-31T23:00:00Z"), from);
        Rental endsJustInside = data.rental("EB-02", at("2026-10-31T23:00:00Z"), from.plusSeconds(1));
        Rental startsJustInside = data.rental("EB-03", to.minusSeconds(1), at("2026-12-01T01:00:00Z"));
        data.rental("EB-04", to, at("2026-12-01T01:00:00Z"));

        assertThat(rentals.findOverlapping(from, to))
                .extracting(Rental::getId)
                .containsExactlyInAnyOrder(endsJustInside.getId(), startsJustInside.getId());
    }

    @Test
    void aUseStillRunningCountsUpToNow() {
        Instant start = Instant.now().minus(Duration.ofMinutes(40));
        data.activeRental("EB-01", start);

        Kpis k = kpis.kpis(null);

        double periodMinutes = Duration.between(k.from(), k.to()).toSeconds() / 60.0;
        assertThat(k.fleet().utilisation() * k.fleet().ebikes() * periodMinutes).isCloseTo(40.0, within(1.0));
    }
}
