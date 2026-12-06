package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import pt.ua.cantinago.orders.domain.TopDishes.DishCount;

/** SCRUM-64 (US11.2): the point of sale's most ordered dishes, to plan production. */
class TopDishesTest {

    private static OrderLine line(long productId, String name, int quantity) {
        return new OrderLine(productId, name, new BigDecimal("1.00"), quantity);
    }

    private static Order order(OrderLine... lines) {
        return new Order(7L, 2L, "Cantina do Crasto", List.of(lines),
                DeliveryLocation.campus(4L, "Edifício 4 — DETI", "4.2.15", 40.63, -8.65), OrderFixtures.T,
                OrderFixtures.T, new BigDecimal("1.50"), "4821", "token");
    }

    @Test
    void countsDishesNotOrders() {
        List<DishCount> top = TopDishes.of(List.of(
                order(line(20, "Francesinha", 2), line(21, "Sopa do dia", 1)),
                order(line(21, "Sopa do dia", 1)),
                order(line(21, "Sopa do dia", 1))), 10);

        assertThat(top).containsExactly(
                new DishCount(21, "Sopa do dia", 3, 3),
                new DishCount(20, "Francesinha", 2, 1));
    }

    /** Same number of dishes: the one in more orders first, then by name. */
    @Test
    void tiesGoToMoreOrdersThenToTheName() {
        List<DishCount> top = TopDishes.of(List.of(
                order(line(20, "Francesinha", 2)),
                order(line(22, "Bacalhau", 1)),
                order(line(22, "Bacalhau", 1)),
                order(line(23, "Arroz de pato", 2)),
                order(line(24, "Alheira", 2))), 10);

        assertThat(top).extracting(DishCount::name)
                .containsExactly("Bacalhau", "Alheira", "Arroz de pato", "Francesinha");
    }

    @Test
    void onlyTheTopOnes() {
        List<Order> orders = IntStream.rangeClosed(1, 12)
                .mapToObj(i -> order(line(i, "Prato " + i, i)))
                .toList();

        List<DishCount> top = TopDishes.of(orders, 10);

        assertThat(top).hasSize(10);
        assertThat(top.getFirst().name()).isEqualTo("Prato 12");
        assertThat(top.getLast().name()).isEqualTo("Prato 3");
    }

    @Test
    void noOrdersNoDishes() {
        assertThat(TopDishes.of(List.of(), 10)).isEmpty();
    }
}
