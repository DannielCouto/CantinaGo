package pt.ua.cantinago.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * US7.9: a telemetry reading that arrives while the e-bike is changing state (a reservation ends, a
 * use ends) updates the battery and must not bring the old state back.
 */
@SpringBootTest(properties = {"cantinago.mqtt.enabled=false", "cantinago.reservations.expiry-check=3600000"})
@Testcontainers
class TelemetryConcurrencyIT {

    private static final String BIKE = "EB-07";
    private static final int READ_BATTERY = 42;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private FleetService fleet;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transaction;

    private final ExecutorService telemetry = Executors.newSingleThreadExecutor();

    /** Each test starts from an available e-bike at its station, whatever the other one left. */
    @BeforeEach
    void bikeAtItsStation() {
        jdbc.update("UPDATE ebikes SET status = 'AVAILABLE', locked = TRUE, battery = 90, station_id = "
                + "(SELECT id FROM stations WHERE name = 'Cantina do Crasto') WHERE code = ?", BIKE);
    }

    @AfterEach
    void stopTelemetry() {
        telemetry.shutdownNow();
    }

    @Test
    void aReadingDuringACancellationDoesNotLeaveTheBikeReserved() throws Exception {
        fleet.reserve(BIKE);

        readingArrivesDuring(() -> fleet.releaseReservation(id()));

        assertThat(column("status")).isEqualTo("AVAILABLE");
        assertThat(column("battery")).isEqualTo(READ_BATTERY);
    }

    @Test
    void aReadingDuringAReturnDoesNotTakeTheBikeFromItsStation() throws Exception {
        Object station = column("station_id");
        fleet.unlock(BIKE, false);

        readingArrivesDuring(() -> fleet.returnBike(id(), (Long) station));

        assertThat(column("status")).isEqualTo("AVAILABLE");
        assertThat(column("station_id")).isEqualTo(station);
        assertThat(column("battery")).isEqualTo(READ_BATTERY);
    }

    /** Makes {@code change}, and commits it only once the reading is waiting for the bike's row. */
    private void readingArrivesDuring(Runnable change) throws Exception {
        Future<?>[] reading = new Future<?>[1];
        transaction.executeWithoutResult(tx -> {
            change.run();
            tx.flush(); // the row is now changed and locked, but not committed
            reading[0] = telemetry.submit(
                    () -> fleet.applyTelemetry(BIKE, READ_BATTERY, null, null, null, Instant.EPOCH));
            await().atMost(Duration.ofSeconds(10)).until(this::someoneWaitsForARow);
        });
        reading[0].get(10, TimeUnit.SECONDS);
    }

    private boolean someoneWaitsForARow() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM pg_locks WHERE NOT granted", Integer.class) > 0;
    }

    private long id() {
        return (Long) column("id");
    }

    private Object column(String name) {
        return jdbc.queryForMap("SELECT * FROM ebikes WHERE code = ?", BIKE).get(name);
    }
}
