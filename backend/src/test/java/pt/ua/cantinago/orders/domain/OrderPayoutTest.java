package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** US9.3: a delivery is paid once, and only once delivered. */
class OrderPayoutTest {

    @Test
    void aDeliveryIsPaidOnce() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        o.markPaid(501L);

        assertThat(o.getPayoutId()).isEqualTo(501L);
        assertThatThrownBy(() -> o.markPaid(502L)).isInstanceOf(IllegalStateException.class);
        assertThat(o.getPayoutId()).isEqualTo(501L);
    }

    @Test
    void anOrderNotDeliveredIsNotPaid() {
        assertThatThrownBy(() -> OrderFixtures.order(OrderStatus.PICKED_UP).markPaid(501L))
                .isInstanceOf(IllegalStateException.class);
    }
}
