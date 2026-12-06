package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import pt.ua.cantinago.orders.domain.FreeTime;
import pt.ua.cantinago.orders.domain.FreeTimeRepository;
import pt.ua.cantinago.orders.domain.WeeklySlot;

/** US5.2: the courier's week of free time is saved as a whole. */
class FreeTimeServiceTest {

    private static final long TIAGO = 6L;
    private static final long RITA = 9L;

    private final FreeTimeRepository repository = mock(FreeTimeRepository.class);
    private final FreeTimeService service = new FreeTimeService(repository);

    private static WeeklySlot slot(DayOfWeek day, String start, String end) {
        return new WeeklySlot(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    /**
     * Review fix: the courier is locked before the week is replaced, so two saves at once run one after
     * the other instead of merging two weeks.
     */
    @Test
    @SuppressWarnings("unchecked")
    void savingLocksTheCourierThenReplacesTheWholeWeek() {
        List<WeeklySlot> week = List.of(slot(DayOfWeek.MONDAY, "14:00", "18:00"), slot(DayOfWeek.FRIDAY, "09:00", "10:00"));
        when(repository.findByCourierIdOrderByDayOfWeekAscStartsAtAsc(TIAGO)).thenReturn(List.of(FreeTime.of(TIAGO, week.get(0))));

        service.replace(TIAGO, week);

        InOrder order = inOrder(repository);
        order.verify(repository).lockCourier(TIAGO);
        order.verify(repository).deleteByCourierId(TIAGO);
        order.verify(repository).flush();
        org.mockito.ArgumentCaptor<List<FreeTime>> saved = org.mockito.ArgumentCaptor.forClass(List.class);
        order.verify(repository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(FreeTime::getCourierId).containsOnly(TIAGO);
        assertThat(saved.getValue()).extracting(FreeTime::toSlot).containsExactlyElementsOf(week);
    }

    @Test
    @SuppressWarnings("unchecked")
    void anEmptyWeekClearsIt() {
        service.replace(TIAGO, List.of());

        verify(repository).deleteByCourierId(TIAGO);
        org.mockito.ArgumentCaptor<List<FreeTime>> saved = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(saved.capture());
        assertThat(saved.getValue()).isEmpty();
    }

    @Test
    void aRefusedWeekLeavesTheOldOne() {
        List<WeeklySlot> week = List.of(slot(DayOfWeek.MONDAY, "14:00", "18:00"), slot(DayOfWeek.MONDAY, "17:00", "19:00"));

        assertThatThrownBy(() -> service.replace(TIAGO, week)).isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).deleteByCourierId(anyLong());
        verify(repository, never()).saveAll(anyList());
    }

    @Test
    void theCourierReadsTheirWeekByDayAndTime() {
        when(repository.findByCourierIdOrderByDayOfWeekAscStartsAtAsc(TIAGO)).thenReturn(List.of(
                FreeTime.of(TIAGO, slot(DayOfWeek.MONDAY, "08:00", "10:00")),
                FreeTime.of(TIAGO, slot(DayOfWeek.FRIDAY, "14:00", "16:00"))));

        assertThat(service.mine(TIAGO)).containsExactly(slot(DayOfWeek.MONDAY, "08:00", "10:00"),
                slot(DayOfWeek.FRIDAY, "14:00", "16:00"));
    }

    /** For SCRUM-46. */
    @Test
    void everyCourierSlotsGroupedByCourier() {
        when(repository.findAll()).thenReturn(List.of(
                FreeTime.of(TIAGO, slot(DayOfWeek.MONDAY, "08:00", "10:00")),
                FreeTime.of(RITA, slot(DayOfWeek.MONDAY, "09:00", "11:00")),
                FreeTime.of(TIAGO, slot(DayOfWeek.TUESDAY, "12:00", "13:00"))));

        Map<Long, List<WeeklySlot>> all = service.all();

        assertThat(all).containsOnlyKeys(TIAGO, RITA);
        assertThat(all.get(TIAGO)).hasSize(2);
    }
}
