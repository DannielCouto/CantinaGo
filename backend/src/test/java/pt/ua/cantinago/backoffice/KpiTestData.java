package pt.ua.cantinago.backoffice;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.fleet.domain.EBikeRepository;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.Ticket;
import pt.ua.cantinago.maintenance.domain.TicketRepository;
import pt.ua.cantinago.maintenance.domain.TicketSource;
import pt.ua.cantinago.orders.domain.DeliveryLocation;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderLine;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.RentalRepository;

/**
 * Past orders, uses and tickets for the indicators tests (US11.1, US11.3), stored on top of the
 * seed data with the times the test needs. Synthetic data only.
 */
public class KpiTestData {

    private final JdbcTemplate jdbc;
    private final OrderRepository orders;
    private final RentalRepository rentals;
    private final TicketRepository tickets;
    private final EBikeRepository ebikes;

    public KpiTestData(JdbcTemplate jdbc, OrderRepository orders, RentalRepository rentals, TicketRepository tickets,
            EBikeRepository ebikes) {
        this.jdbc = jdbc;
        this.orders = orders;
        this.rentals = rentals;
        this.tickets = tickets;
        this.ebikes = ebikes;
    }

    /** An order of Inês created at {@code createdAt}, now in {@code status}, with the given times. */
    public Order order(OrderStatus status, Instant createdAt, Instant readyAt, Instant deliveredAt) {
        Map<String, Object> product = jdbc.queryForMap(
                "SELECT p.id, p.name, v.id AS vendor_id, v.name AS vendor_name FROM products p"
                        + " JOIN vendors v ON v.id = p.vendor_id ORDER BY p.id LIMIT 1");
        Map<String, Object> building = jdbc.queryForMap("SELECT id, name FROM buildings ORDER BY id LIMIT 1");
        Order o = new Order(userId("ines@ua.test"), ((Number) product.get("vendor_id")).longValue(),
                (String) product.get("vendor_name"),
                List.of(new OrderLine(((Number) product.get("id")).longValue(), (String) product.get("name"),
                        new BigDecimal("4.50"), 1)),
                DeliveryLocation.campus(((Number) building.get("id")).longValue(), (String) building.get("name"),
                        "4.2.15", 40.63, -8.65),
                createdAt.plus(Duration.ofHours(1)), createdAt, new BigDecimal("1.50"), "4821",
                UUID.randomUUID().toString());
        ReflectionTestUtils.setField(o, "status", status);
        ReflectionTestUtils.setField(o, "readyAt", readyAt);
        ReflectionTestUtils.setField(o, "deliveredAt", deliveredAt);
        return orders.save(o);
    }

    /** A use of e-bike {@code code} by Tiago, ended at {@code end}. */
    public Rental rental(String code, Instant start, Instant end) {
        long ebikeId = ebikes.findByCode(code).orElseThrow().getId();
        Rental r = new Rental(userId("tiago@ua.test"), ebikeId, code, null, start, 120);
        r.end(stationOf(ebikeId), end);
        return rentals.save(r);
    }

    /** A use of e-bike {@code code} by Rui, cancelled at no cost at {@code end} (US7.2). */
    public Rental cancelledRental(String code, Instant start, Instant end) {
        long ebikeId = ebikes.findByCode(code).orElseThrow().getId();
        Rental r = new Rental(userId("rui@ua.test"), ebikeId, code, stationOf(ebikeId), start, 120);
        r.cancel(end);
        return rentals.save(r);
    }

    /** A use of e-bike {@code code} by Inês that is still running. */
    public Rental activeRental(String code, Instant start) {
        long ebikeId = ebikes.findByCode(code).orElseThrow().getId();
        return rentals.save(new Rental(userId("ines@ua.test"), ebikeId, code, stationOf(ebikeId), start, 120));
    }

    /** A ticket on e-bike {@code code} opened and closed at the given times (SLA 24 h normal, 4 h critical). */
    public Ticket closedTicket(String code, Severity severity, Instant openedAt, Instant closedAt) {
        long ebikeId = ebikes.findByCode(code).orElseThrow().getId();
        Ticket t = Ticket.open(ebikeId, code, severity, "avaria", TicketSource.OPERATOR, openedAt,
                Duration.ofHours(24), Duration.ofHours(4));
        long technician = userId("joao@ua.test");
        t.assign(technician);
        t.close(technician, "reparada", closedAt);
        return tickets.save(t);
    }

    public void clear() {
        jdbc.update("DELETE FROM tickets");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM rentals");
    }

    private long userId(String email) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    private long stationOf(long ebikeId) {
        Long station = jdbc.queryForObject("SELECT station_id FROM ebikes WHERE id = ?", Long.class, ebikeId);
        return station != null ? station : jdbc.queryForObject("SELECT MIN(id) FROM stations", Long.class);
    }
}
