package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import pt.ua.cantinago.backoffice.CourierSlot;
import pt.ua.cantinago.orders.domain.WeeklySlot;

/** SCRUM-46: backoffice reads the couriers' free time from orders. */
class OrderFreeTimeSourceTest {

    @Test
    void everyCourierSlotWithItsCourier() {
        FreeTimeService freeTime = mock(FreeTimeService.class);
        when(freeTime.all()).thenReturn(Map.of(6L, List.of(new WeeklySlot(DayOfWeek.MONDAY, LocalTime.of(12, 0), LocalTime.of(14, 0))),
                9L, List.of(new WeeklySlot(DayOfWeek.FRIDAY, LocalTime.of(19, 0), LocalTime.of(21, 0)))));

        assertThat(new OrderFreeTimeSource(freeTime).slots()).containsExactlyInAnyOrder(
                new CourierSlot(6L, DayOfWeek.MONDAY, LocalTime.of(12, 0), LocalTime.of(14, 0)),
                new CourierSlot(9L, DayOfWeek.FRIDAY, LocalTime.of(19, 0), LocalTime.of(21, 0)));
    }
}
