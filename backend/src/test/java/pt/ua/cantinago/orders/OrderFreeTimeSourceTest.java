package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.backoffice.CourierSlot;
import pt.ua.cantinago.orders.domain.WeeklySlot;

/** SCRUM-46: backoffice reads the couriers' free time from orders. */
class OrderFreeTimeSourceTest {

    private final FreeTimeService freeTime = mock(FreeTimeService.class);
    private final AccountService accounts = mock(AccountService.class);

    private static UserAccount courier(long id) {
        UserAccount u = new UserAccount("Estafeta " + id, "e" + id + "@ua.test", Set.of(Role.COURIER));
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    @Test
    void everyCourierSlotWithItsCourier() {
        when(accounts.usersWithRole(Role.COURIER)).thenReturn(List.of(courier(6L), courier(9L)));
        when(freeTime.all()).thenReturn(Map.of(6L, List.of(new WeeklySlot(DayOfWeek.MONDAY, LocalTime.of(12, 0), LocalTime.of(14, 0))),
                9L, List.of(new WeeklySlot(DayOfWeek.FRIDAY, LocalTime.of(19, 0), LocalTime.of(21, 0)))));

        assertThat(new OrderFreeTimeSource(freeTime, accounts).slots()).containsExactlyInAnyOrder(
                new CourierSlot(6L, DayOfWeek.MONDAY, LocalTime.of(12, 0), LocalTime.of(14, 0)),
                new CourierSlot(9L, DayOfWeek.FRIDAY, LocalTime.of(19, 0), LocalTime.of(21, 0)));
    }

    /** Review fix: someone who is no longer a courier is not expected, even if their free time is still stored. */
    @Test
    void someoneNoLongerACourierIsLeftOut() {
        when(accounts.usersWithRole(Role.COURIER)).thenReturn(List.of(courier(9L)));
        when(freeTime.all()).thenReturn(Map.of(6L, List.of(new WeeklySlot(DayOfWeek.MONDAY, LocalTime.of(12, 0), LocalTime.of(14, 0))),
                9L, List.of(new WeeklySlot(DayOfWeek.FRIDAY, LocalTime.of(19, 0), LocalTime.of(21, 0)))));

        assertThat(new OrderFreeTimeSource(freeTime, accounts).slots()).extracting(CourierSlot::courierId).containsOnly(9L);
    }
}
