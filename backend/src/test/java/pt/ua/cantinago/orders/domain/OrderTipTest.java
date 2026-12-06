package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;
import org.junit.jupiter.params.provider.ValueSource;

/** SCRUM-58: after the delivery, the customer may tip the courier once, from 0.50 to 10.00 EUR. */
class OrderTipTest {

    @ParameterizedTest
    @ValueSource(strings = {"0.50", "10.00"})
    void tipsFrom50CentsTo10Euros(String amount) {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);

        o.tip(new BigDecimal(amount));

        assertThat(o.getTip()).isEqualByComparingTo(amount);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.49", "10.01", "0", "-1.00", "1.005"})
    void noOtherAmount(String amount) {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);

        assertThatThrownBy(() -> o.tip(new BigDecimal(amount))).isInstanceOf(IllegalArgumentException.class);
        assertThat(o.getTip()).isZero();
    }

    @Test
    void tippedOnce() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        o.tip(new BigDecimal("1.00"));

        assertThatThrownBy(() -> o.tip(new BigDecimal("2.00"))).isInstanceOf(IllegalStateException.class);
        assertThat(o.getTip()).isEqualByComparingTo("1.00");
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "DELIVERED", mode = Mode.EXCLUDE)
    void onlyADeliveredOrder(OrderStatus status) {
        Order o = OrderFixtures.order(status);

        assertThatThrownBy(() -> o.tip(new BigDecimal("1.00"))).isInstanceOf(IllegalStateException.class);
        assertThat(o.getTip()).isZero();
    }

    /** US9.3: once the delivery is in a payout, a tip would never reach the courier. */
    @Test
    void notAfterTheCourierWasPaid() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        o.markPaid(5L);

        assertThatThrownBy(() -> o.tip(new BigDecimal("1.00"))).isInstanceOf(IllegalStateException.class);
        assertThat(o.getTip()).isZero();
    }

    /** BR14: the whole tip goes to the courier, on top of the fee; it is part of what the customer paid. */
    @Test
    void theCourierEarnsTheWholeTip() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);

        o.tip(new BigDecimal("1.20"));

        assertThat(o.courierEarning()).isEqualByComparingTo("2.70");
        assertThat(o.total()).isEqualByComparingTo("7.20");
    }
}
