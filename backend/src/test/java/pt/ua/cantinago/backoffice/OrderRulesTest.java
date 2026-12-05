package pt.ua.cantinago.backoffice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** BR18 values in the delivery rules (SCRUM-49). */
class OrderRulesTest {

    private static OrderRules withRange(String kmPerPercent, int margin) {
        OrderRules d = OrderRules.defaults();
        return new OrderRules(d.serviceRadiusKm(), d.campusLatitude(), d.campusLongitude(), d.campusFee(),
                d.addressFee(), d.minLeadMinutes(), d.maxOrdersNormalBike(), d.maxOrdersCargoBike(),
                d.acceptSeconds(), kmPerPercent == null ? null : new BigDecimal(kmPerPercent), margin);
    }

    @Test
    void defaultsAreHalfAKilometrePerPercentWithTwentyPercentMargin() {
        assertThat(OrderRules.defaults().kmPerBatteryPercent()).isEqualByComparingTo("0.5");
        assertThat(OrderRules.defaults().rangeMarginPercent()).isEqualTo(20);
    }

    @Test
    void rangeMustBePositive() {
        assertThatThrownBy(() -> withRange("0", 20)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> withRange(null, 20)).isInstanceOf(IllegalArgumentException.class);
        assertThat(withRange("0.01", 20).kmPerBatteryPercent()).isEqualByComparingTo("0.01");
    }

    @Test
    void marginMustNotBeNegative() {
        assertThatThrownBy(() -> withRange("0.5", -1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(withRange("0.5", 0).rangeMarginPercent()).isZero();
    }
}
