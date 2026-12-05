package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.orders.domain.ProblemReport.Item;

/** SCRUM-61: the customer reports what was missing or wrong; the assistance decides the refund. */
class ProblemReportTest {

    private static final Instant T = OrderFixtures.T;
    private static final long SOFIA = 4L;

    /** Delivered: 2× Francesinha (4.50) and 1× Sopa do dia (0.80). */
    private static Order delivered() {
        Order o = new Order(7L, 2L, "Cantina do Crasto",
                List.of(new OrderLine(20L, "Francesinha", new BigDecimal("4.50"), 2),
                        new OrderLine(21L, "Sopa do dia", new BigDecimal("0.80"), 1)),
                DeliveryLocation.campus(4L, "Edifício 4 — DETI", "4.2.15", 40.63, -8.65), T, T,
                new BigDecimal("1.50"), "4821", "pickup-token");
        ReflectionTestUtils.setField(o, "id", 101L);
        ReflectionTestUtils.setField(o, "status", OrderStatus.DELIVERED);
        return o;
    }

    private static ProblemReport report(Item... items) {
        return ProblemReport.of(delivered(), "Faltou a sopa", List.of(items), null, T);
    }

    @Test
    void theRefundIsWhatTheChosenDishesCost() {
        ProblemReport r = report(new Item(21L, 1), new Item(20L, 1));

        assertThat(r.getRefundAmount()).isEqualByComparingTo("5.30");
        assertThat(r.getLines()).containsExactly(
                new ProblemLine(21L, "Sopa do dia", 1, new BigDecimal("0.80")),
                new ProblemLine(20L, "Francesinha", 1, new BigDecimal("4.50")));
        assertThat(r.getStatus()).isEqualTo(ProblemStatus.PENDING);
        assertThat(r.getOrderId()).isEqualTo(101L);
        assertThat(r.getCustomerId()).isEqualTo(7L);
        assertThat(r.getReportedAt()).isEqualTo(T);
    }

    /** Boundaries: 1 up to the quantity ordered. */
    @Test
    void atMostTheQuantityOrdered() {
        assertThat(report(new Item(20L, 2)).getRefundAmount()).isEqualByComparingTo("9.00");
        assertThatThrownBy(() -> report(new Item(20L, 3))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> report(new Item(20L, 0))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyDishesOfTheOrder() {
        assertThatThrownBy(() -> report(new Item(99L, 1))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void eachDishOnce() {
        assertThatThrownBy(() -> report(new Item(20L, 1), new Item(20L, 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void atLeastOneDish() {
        assertThatThrownBy(ProblemReportTest::report).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyADeliveredOrder() {
        Order o = delivered();
        ReflectionTestUtils.setField(o, "status", OrderStatus.PICKED_UP);

        assertThatThrownBy(() -> ProblemReport.of(o, "x", List.of(new Item(21L, 1)), null, T))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void approving() {
        ProblemReport r = report(new Item(21L, 1));

        r.approve(SOFIA, T);

        assertThat(r.getStatus()).isEqualTo(ProblemStatus.APPROVED);
        assertThat(r.getDecidedBy()).isEqualTo(SOFIA);
        assertThat(r.getDecidedAt()).isEqualTo(T);
    }

    @Test
    void rejectingKeepsTheReason() {
        ProblemReport r = report(new Item(21L, 1));

        r.reject(SOFIA, "A sopa foi entregue", T);

        assertThat(r.getStatus()).isEqualTo(ProblemStatus.REJECTED);
        assertThat(r.getRejectionReason()).isEqualTo("A sopa foi entregue");
    }

    @Test
    void decidedOnlyOnce() {
        ProblemReport r = report(new Item(21L, 1));
        r.reject(SOFIA, "x", T);

        assertThatThrownBy(() -> r.approve(SOFIA, T)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> r.reject(SOFIA, "y", T)).isInstanceOf(IllegalStateException.class);
        assertThat(r.getStatus()).isEqualTo(ProblemStatus.REJECTED);
    }
}
