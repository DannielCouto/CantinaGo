package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import pt.ua.cantinago.orders.PaymentMethod;

/** Order lifecycle, Product Specs 3.3. */
class OrderLifecycleTest {

    private static final Instant T = Instant.parse("2026-11-24T12:00:00Z");

    private static Order order(OrderStatus status) {
        return OrderFixtures.order(status);
    }

    /** US4.2: paid → ready when the staff marks it. */
    @Test
    void paidOrderBecomesReady() {
        Order o = order(OrderStatus.PAID);

        o.markReady(T);

        assertThat(o.getStatus()).isEqualTo(OrderStatus.READY);
        assertThat(o.getReadyAt()).isEqualTo(T);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"AWAITING_PAYMENT", "READY", "ASSIGNED", "PICKED_UP", "DELIVERED", "CANCELLED"})
    void onlyAPaidOrderCanBeMarkedReady(OrderStatus status) {
        assertThatThrownBy(() -> order(status).markReady(T)).isInstanceOf(IllegalStateException.class);
    }

    /** US3.4: cancelled before preparation; a paid one must be refunded. */
    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"AWAITING_PAYMENT", "PAID"})
    void cancelBeforePreparation(OrderStatus status) {
        Order o = order(status);

        boolean refund = o.cancel();

        assertThat(o.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(refund).isEqualTo(status == OrderStatus.PAID);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"READY", "ASSIGNED", "PICKED_UP", "DELIVERED", "CANCELLED"})
    void cannotCancelOncePreparationStarted(OrderStatus status) {
        assertThatThrownBy(() -> order(status).cancel()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void markPaidOnlyFromAwaitingPayment() {
        assertThatThrownBy(() -> order(OrderStatus.CANCELLED).markPaid(PaymentMethod.CARD))
                .isInstanceOf(IllegalStateException.class);
    }
}
