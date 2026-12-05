package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;
import org.junit.jupiter.params.provider.ValueSource;

/** SCRUM-60: the customer rates a delivery once, from 1 to 5 stars. */
class OrderRatingTest {

    private static final java.time.Instant T = OrderFixtures.T;

    @ParameterizedTest
    @ValueSource(ints = {1, 5})
    void starsFrom1To5(int stars) {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);

        o.rate(stars, "Rápido", T);

        assertThat(o.getRating()).isEqualTo(new Rating(stars, "Rápido", T));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 6})
    void noOtherNumberOfStars(int stars) {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);

        assertThatThrownBy(() -> o.rate(stars, "", T)).isInstanceOf(IllegalArgumentException.class);
        assertThat(o.getRating()).isNull();
    }

    @Test
    void ratedOnce() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        o.rate(4, "", T);

        assertThatThrownBy(() -> o.rate(1, "", T)).isInstanceOf(IllegalStateException.class);
        assertThat(o.getRating().stars()).isEqualTo(4);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "DELIVERED", mode = Mode.EXCLUDE)
    void onlyADeliveredOrder(OrderStatus status) {
        Order o = OrderFixtures.order(status);

        assertThatThrownBy(() -> o.rate(5, "", T)).isInstanceOf(IllegalStateException.class);
    }
}
