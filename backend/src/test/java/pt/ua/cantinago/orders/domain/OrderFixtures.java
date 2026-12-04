package pt.ua.cantinago.orders.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.test.util.ReflectionTestUtils;

/** An order of Inês at the Cantina do Crasto, in any state, for tests. */
public final class OrderFixtures {

    public static final Instant T = Instant.parse("2026-11-24T12:00:00Z");

    private OrderFixtures() {}

    public static Order order(OrderStatus status) {
        Order o = new Order(7L, 2L, "Cantina do Crasto",
                List.of(new OrderLine(20L, "Francesinha", new BigDecimal("4.50"), 1)),
                DeliveryLocation.campus(4L, "Edifício 4 — DETI", "4.2.15", 40.63, -8.65), T, T,
                new BigDecimal("1.50"), "4821", "pickup-token");
        ReflectionTestUtils.setField(o, "status", status);
        return o;
    }
}
