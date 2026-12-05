package pt.ua.cantinago.backoffice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** US5.3: the grid uses every courier's free time and the minimum from the delivery rules. */
class CourierCoverageServiceTest {

    @Test
    void usesTheFreeTimeAndTheMinimumFromTheRules() {
        FreeTimeSource source = mock(FreeTimeSource.class);
        OrderRulesService rules = mock(OrderRulesService.class);
        OrderRules d = OrderRules.defaults();
        when(rules.current()).thenReturn(new OrderRules(d.serviceRadiusKm(), d.campusLatitude(), d.campusLongitude(),
                d.campusFee(), d.addressFee(), d.minLeadMinutes(), d.maxOrdersNormalBike(), d.maxOrdersCargoBike(),
                d.acceptSeconds(), d.kmPerBatteryPercent(), d.rangeMarginPercent(), 3));
        when(source.slots()).thenReturn(List.of(new CourierSlot(6L, DayOfWeek.MONDAY, LocalTime.of(12, 0), LocalTime.of(13, 0))));

        CourierCoverage c = new CourierCoverageService(source, rules).current();

        assertThat(c.minimum()).isEqualTo(3);
        assertThat(c.days().get(0).counts().get(4)).isEqualTo(1); // Monday 12:00
    }
}
