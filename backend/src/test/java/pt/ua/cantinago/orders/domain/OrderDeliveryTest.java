package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Lifecycle 3.3 from ready to delivered (US6.1, US4.3, US3.7) and BR14. */
class OrderDeliveryTest {

    private static final Instant T = OrderFixtures.T;

    private static Order ready() {
        return OrderFixtures.order(OrderStatus.READY);
    }

    @Test
    void acceptingAssignsTheCourier() {
        Order o = ready();

        o.assign(6L, T);

        assertThat(o.getStatus()).isEqualTo(OrderStatus.ASSIGNED);
        assertThat(o.getCourierId()).isEqualTo(6L);
    }

    @Test
    void onlyAReadyOrderCanBeAssigned() {
        assertThatThrownBy(() -> OrderFixtures.order(OrderStatus.PAID).assign(6L, T))
                .isInstanceOf(IllegalStateException.class);
    }

    /** US4.3: the right QR hands the bag over; a QR of another order is refused and nothing changes. */
    @Test
    void pickupNeedsTheOrdersOwnQr() {
        Order o = ready();
        o.assign(6L, T);

        assertThatThrownBy(() -> o.pickUp("another-order-token", T)).isInstanceOf(WrongCodeException.class);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.ASSIGNED);

        o.pickUp("pickup-token", T);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.PICKED_UP);
    }

    /** US3.7: the customer's code confirms the delivery; a wrong one keeps the order picked up. */
    @Test
    void deliveryNeedsTheCustomersCode() {
        Order o = ready();
        o.assign(6L, T);
        o.pickUp("pickup-token", T);

        assertThatThrownBy(() -> o.deliver(6L, "1111", T)).isInstanceOf(WrongCodeException.class);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.PICKED_UP);

        o.deliver(6L, "4821", T);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(o.getDeliveredAt()).isEqualTo(T);
    }

    @Test
    void onlyTheAssignedCourierDelivers() {
        Order o = ready();
        o.assign(6L, T);
        o.pickUp("pickup-token", T);

        assertThatThrownBy(() -> o.deliver(99L, "4821", T)).isInstanceOf(IllegalStateException.class);
    }

    /** BR14: the courier earns the whole fee and tip of a delivered order; nothing otherwise. */
    @Test
    void br14EarningIsFeePlusTipOnceDelivered() {
        Order o = ready();
        ReflectionTestUtils.setField(o, "tip", new BigDecimal("0.50"));
        assertThat(o.courierEarning()).isEqualByComparingTo("0.00");

        o.assign(6L, T);
        o.pickUp("pickup-token", T);
        o.deliver(6L, "4821", T);

        assertThat(o.courierEarning()).isEqualByComparingTo("2.00");
    }

    @Test
    void br14CancelledOrderEarnsNothing() {
        Order o = OrderFixtures.order(OrderStatus.PAID);
        o.cancel();

        assertThat(o.courierEarning()).isEqualByComparingTo("0.00");
    }
}
