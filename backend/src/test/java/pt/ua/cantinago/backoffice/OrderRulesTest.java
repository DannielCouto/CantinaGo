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
                d.acceptSeconds(), kmPerPercent == null ? null : new BigDecimal(kmPerPercent), margin,
                d.minCouriersPerHour());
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

    /** SCRUM-46: fewer couriers than this in an hour is a shortage. */
    @Test
    void minimumCouriersPerHourDefaultsToTwoAndIsNotNegative() {
        OrderRules d = OrderRules.defaults();
        assertThat(d.minCouriersPerHour()).isEqualTo(2);
        assertThat(new OrderRules(d.serviceRadiusKm(), d.campusLatitude(), d.campusLongitude(), d.campusFee(),
                d.addressFee(), d.minLeadMinutes(), d.maxOrdersNormalBike(), d.maxOrdersCargoBike(), d.acceptSeconds(),
                d.kmPerBatteryPercent(), d.rangeMarginPercent(), 0).minCouriersPerHour()).isZero();
        assertThatThrownBy(() -> new OrderRules(d.serviceRadiusKm(), d.campusLatitude(), d.campusLongitude(),
                d.campusFee(), d.addressFee(), d.minLeadMinutes(), d.maxOrdersNormalBike(), d.maxOrdersCargoBike(),
                d.acceptSeconds(), d.kmPerBatteryPercent(), d.rangeMarginPercent(), -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** SCRUM-53: the manager moves the service area (BR10) on the map; the other rules stay. */
    @Test
    void theServiceAreaChangesAlone() {
        OrderRules d = OrderRules.defaults();

        OrderRules moved = d.withServiceArea(new BigDecimal("1.5"), 40.63331, -8.65954);

        assertThat(moved.serviceRadiusKm()).isEqualByComparingTo("1.5");
        assertThat(moved.campusLatitude()).isEqualTo(40.63331);
        assertThat(moved.campusLongitude()).isEqualTo(-8.65954);
        assertThat(moved).usingRecursiveComparison()
                .ignoringFields("serviceRadiusKm", "campusLatitude", "campusLongitude").isEqualTo(d);
    }
}
