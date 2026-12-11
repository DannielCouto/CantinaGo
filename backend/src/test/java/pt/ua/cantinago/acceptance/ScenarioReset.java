package pt.ua.cantinago.acceptance;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Every scenario starts from the seed data: no reservations or rentals, the fleet as seeded. */
public class ScenarioReset {

    private static List<Map<String, Object>> seededFleet;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestClock clock;

    @Autowired
    private SwitchablePaymentGateway gateway;

    @Before(order = 0)
    public void snapshotFleetOnce() {
        if (seededFleet == null) {
            seededFleet = jdbc.queryForList("SELECT id, status, battery, station_id, locked, latitude, longitude, last_telemetry_at FROM ebikes");
        }
    }

    @After(order = 0)
    public void restore() {
        jdbc.update("UPDATE products SET sold_out = FALSE");
        // SCRUM-53: the service area as seeded (V9): 2 km around the Reitoria.
        jdbc.update("UPDATE order_rules SET service_radius_km = 2.0, campus_latitude = 40.63128,"
                + " campus_longitude = -8.65744 WHERE id = 1");
        jdbc.update("DELETE FROM vendor_order_hours");
        jdbc.update("INSERT INTO vendor_order_hours (vendor_id, opens_at, closes_at)"
                + " SELECT vendor_id, opens_at, closes_at FROM vendor_hours");
        jdbc.update("DELETE FROM tickets");
        jdbc.update("DELETE FROM charges");
        jdbc.update("DELETE FROM problem_reports");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM payout_runs");
        jdbc.update("DELETE FROM courier_availability");
        jdbc.update("DELETE FROM courier_free_time");
        jdbc.update("DELETE FROM ebike_moves");
        jdbc.update("DELETE FROM rentals");
        jdbc.update("DELETE FROM reservations");
        // SCRUM-1133: accounts created through the API (the seeded ones have no creator).
        jdbc.update("DELETE FROM users WHERE created_by IS NOT NULL");
        List<Object> seededIds = seededFleet.stream().map(b -> b.get("id")).toList();
        jdbc.queryForList("SELECT id FROM ebikes", Long.class).stream()
                .filter(id -> !seededIds.contains(id))
                .forEach(id -> jdbc.update("DELETE FROM ebikes WHERE id = ?", id));
        for (Map<String, Object> bike : seededFleet) {
            jdbc.update("UPDATE ebikes SET status = ?, battery = ?, station_id = ?, locked = ?,"
                            + " latitude = ?, longitude = ?, last_telemetry_at = ?, maintenance_pending = FALSE WHERE id = ?",
                    bike.get("status"), bike.get("battery"), bike.get("station_id"), bike.get("locked"),
                    bike.get("latitude"), bike.get("longitude"), bike.get("last_telemetry_at"), bike.get("id"));
        }
        clock.reset();
        gateway.decline(false);
    }
}
