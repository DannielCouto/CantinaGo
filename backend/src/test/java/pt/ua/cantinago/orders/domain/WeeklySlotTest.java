package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** US5.2: the courier's weekly free time. */
class WeeklySlotTest {

    private static WeeklySlot slot(DayOfWeek day, String start, String end) {
        return new WeeklySlot(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    @ParameterizedTest(name = "{0}–{1} refused")
    @CsvSource({"14:00, 14:00", "18:00, 14:00", "14:10, 18:00", "14:00, 18:05", "23:00, 00:00"})
    void startBeforeEndOnTheQuarterHour(String start, String end) {
        assertThatThrownBy(() -> slot(DayOfWeek.MONDAY, start, end)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aQuarterHourSlotIsFine() {
        assertThat(slot(DayOfWeek.MONDAY, "23:30", "23:45").end()).isEqualTo(LocalTime.parse("23:45"));
    }

    @Test
    void overlappingSlotsOnTheSameDayAreRefused() {
        List<WeeklySlot> week = List.of(slot(DayOfWeek.TUESDAY, "14:00", "16:00"), slot(DayOfWeek.MONDAY, "08:00", "10:00"),
                slot(DayOfWeek.TUESDAY, "15:45", "18:00"));

        assertThatThrownBy(() -> WeeklySlot.checkWeek(week))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("TUESDAY");
    }

    @Test
    void touchingSlotsAndOtherDaysAreFine() {
        List<WeeklySlot> week = List.of(slot(DayOfWeek.TUESDAY, "12:00", "14:00"), slot(DayOfWeek.TUESDAY, "10:00", "12:00"),
                slot(DayOfWeek.WEDNESDAY, "11:00", "13:00"));

        assertThatCode(() -> WeeklySlot.checkWeek(week)).doesNotThrowAnyException();
        assertThatCode(() -> WeeklySlot.checkWeek(List.of())).doesNotThrowAnyException();
    }

    @Test
    void atMostTwentySlots() {
        assertThatCode(() -> WeeklySlot.checkWeek(Collections.nCopies(1, slot(DayOfWeek.MONDAY, "08:00", "09:00"))))
                .doesNotThrowAnyException();
        List<WeeklySlot> many = new java.util.ArrayList<>();
        for (int i = 0; i < 21; i++) {
            many.add(slot(DayOfWeek.of(i % 7 + 1), String.format("%02d:00", 8 + i / 7), String.format("%02d:00", 9 + i / 7)));
        }
        assertThatCode(() -> WeeklySlot.checkWeek(many.subList(0, 20))).doesNotThrowAnyException();
        assertThatThrownBy(() -> WeeklySlot.checkWeek(many)).isInstanceOf(IllegalArgumentException.class);
    }
}
