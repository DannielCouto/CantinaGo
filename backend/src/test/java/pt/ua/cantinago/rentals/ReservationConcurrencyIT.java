package pt.ua.cantinago.rentals;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;
import pt.ua.cantinago.fleet.domain.EBikeRepository;
import pt.ua.cantinago.fleet.domain.EBikeStatus;

/**
 * Product Specs 4.1: when two couriers reserve the same e-bike at the same time, only one can
 * succeed; a courier firing two reservations at once also gets only one (BR7).
 */
@SpringBootTest(properties = {"cantinago.mqtt.enabled=false", "cantinago.reservations.expiry-check=3600000"})
@Testcontainers
class ReservationConcurrencyIT {

    private static final int COURIERS = 8;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private RentalService rentals;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private EBikeRepository ebikes;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM reservations");
        jdbc.update("UPDATE ebikes SET status = 'AVAILABLE' WHERE code IN ('EB-07', 'EB-08', 'EB-09')");
    }

    @Test
    void onlyOneOfManyCouriersGetsTheSameBike() throws Exception {
        List<Long> couriers = new ArrayList<>();
        for (int n = 2; n < 2 + COURIERS; n++) {
            couriers.add(users.findByEmailIgnoreCase("estafeta" + n + "@ua.test").orElseThrow().getId());
        }

        List<Boolean> results = runTogether(couriers.stream()
                .<Callable<Boolean>>map(id -> () -> succeeds(() -> rentals.reserve(id, "EB-07")))
                .toList());

        assertThat(results).containsOnlyOnce(true);
        assertThat(ebikes.findByCode("EB-07").orElseThrow().getStatus()).isEqualTo(EBikeStatus.RESERVED);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM reservations WHERE status = 'ACTIVE'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void oneCourierFiringTwoReservationsGetsOnlyOne() throws Exception {
        long tiago = users.findByEmailIgnoreCase("tiago@ua.test").orElseThrow().getId();

        List<Boolean> results = runTogether(List.of(
                () -> succeeds(() -> rentals.reserve(tiago, "EB-08")),
                () -> succeeds(() -> rentals.reserve(tiago, "EB-09"))));

        assertThat(results).containsOnlyOnce(true);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM reservations WHERE status = 'ACTIVE' AND courier_id = ?", Integer.class, tiago))
                .isEqualTo(1);
        // The loser's bike must not stay reserved without a reservation.
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ebikes WHERE status = 'RESERVED'", Integer.class)).isEqualTo(1);
    }

    private static boolean succeeds(Runnable action) {
        try {
            action.run();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static List<Boolean> runTogether(List<Callable<Boolean>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (Callable<Boolean> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<Boolean> results = new ArrayList<>();
            for (Future<Boolean> f : futures) {
                results.add(f.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
