package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** BR18: the e-bike's battery must cover the trip with a margin (0.5 km per %, 20 % margin). */
class BatteryRangeTest {

    private static final BigDecimal KM_PER_PERCENT = new BigDecimal("0.5");

    @ParameterizedTest(name = "{1} % for {0} km → {2}")
    @CsvSource({
        "5.0, 12, true",   // needs 6.0 km, has 6.0
        "5.0, 11, false",  // needs 6.0 km, has 5.5
        "2.5, 6, true",    // needs 3.0, has 3.0
        "2.5, 5, false",   // needs 3.0, has 2.5
        "0.0, 0, true",    // nothing to ride
        "0.1, 0, false",   // an empty battery goes nowhere
    })
    void br18BoundaryValues(double tripKm, int battery, boolean expected) {
        assertThat(BatteryRange.canComplete(battery, tripKm, KM_PER_PERCENT, 20)).isEqualTo(expected);
    }

    @Test
    void withoutMarginTheWholeRangeCounts() {
        assertThat(BatteryRange.canComplete(10, 5.0, KM_PER_PERCENT, 0)).isTrue();
        assertThat(BatteryRange.canComplete(10, 5.01, KM_PER_PERCENT, 0)).isFalse();
    }

    @Test
    void negativeTripIsRefused() {
        assertThatThrownBy(() -> BatteryRange.canComplete(50, -1, KM_PER_PERCENT, 20))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
