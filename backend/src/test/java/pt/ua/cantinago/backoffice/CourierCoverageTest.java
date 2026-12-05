package pt.ua.cantinago.backoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** US5.3: couriers expected per weekday and hour, from their free time (SCRUM-45). */
class CourierCoverageTest {

    private static CourierSlot slot(long courier, DayOfWeek day, String start, String end) {
        return new CourierSlot(courier, day, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static int count(CourierCoverage c, DayOfWeek day, int hour) {
        return c.days().stream().filter(d -> d.day() == day).findFirst().orElseThrow()
                .counts().get(c.hours().indexOf(hour));
    }

    @Test
    void hoursRunFromEightToTwentyTwoEveryDay() {
        CourierCoverage c = CourierCoverage.of(List.of(), 2);

        assertThat(c.hours()).containsExactly(8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21);
        assertThat(c.days()).extracting(CourierCoverage.Day::day).containsExactly(DayOfWeek.values());
        assertThat(c.minimum()).isEqualTo(2);
    }

    @Test
    void aCourierCountsOnlyInHoursTheirFreeTimeCoversWhole() {
        CourierCoverage c = CourierCoverage.of(List.of(slot(6, DayOfWeek.MONDAY, "11:30", "14:00")), 2);

        assertThat(count(c, DayOfWeek.MONDAY, 11)).isZero();
        assertThat(count(c, DayOfWeek.MONDAY, 12)).isEqualTo(1);
        assertThat(count(c, DayOfWeek.MONDAY, 13)).isEqualTo(1);
        assertThat(count(c, DayOfWeek.MONDAY, 14)).isZero();
        assertThat(count(c, DayOfWeek.TUESDAY, 12)).isZero();
    }

    @Test
    void touchingSlotsOfOneCourierCoverTheHourAcrossTheJoin() {
        CourierCoverage c = CourierCoverage.of(List.of(slot(6, DayOfWeek.MONDAY, "10:00", "11:30"),
                slot(6, DayOfWeek.MONDAY, "11:30", "13:00")), 2);

        assertThat(count(c, DayOfWeek.MONDAY, 11)).isEqualTo(1);
    }

    @Test
    void aGapInsideTheHourBreaksIt() {
        CourierCoverage c = CourierCoverage.of(List.of(slot(6, DayOfWeek.MONDAY, "12:00", "12:15"),
                slot(6, DayOfWeek.MONDAY, "12:30", "13:00")), 2);

        assertThat(count(c, DayOfWeek.MONDAY, 12)).isZero();
    }

    @Test
    void twoCouriersEachCoveringHalfAnHourDoNotMakeOne() {
        CourierCoverage c = CourierCoverage.of(List.of(slot(6, DayOfWeek.MONDAY, "10:00", "11:30"),
                slot(9, DayOfWeek.MONDAY, "11:30", "13:00")), 2);

        assertThat(count(c, DayOfWeek.MONDAY, 11)).isZero();
    }

    @Test
    void severalCouriersAreAddedUp() {
        CourierCoverage c = CourierCoverage.of(List.of(slot(6, DayOfWeek.FRIDAY, "19:00", "21:00"),
                slot(9, DayOfWeek.FRIDAY, "18:00", "22:00"), slot(12, DayOfWeek.FRIDAY, "20:00", "23:45")), 2);

        assertThat(count(c, DayOfWeek.FRIDAY, 18)).isEqualTo(1);
        assertThat(count(c, DayOfWeek.FRIDAY, 19)).isEqualTo(2);
        assertThat(count(c, DayOfWeek.FRIDAY, 20)).isEqualTo(3);
        assertThat(count(c, DayOfWeek.FRIDAY, 21)).isEqualTo(2);
    }

    @Test
    void edgeHours() {
        CourierCoverage c = CourierCoverage.of(List.of(slot(6, DayOfWeek.SUNDAY, "07:00", "09:00"),
                slot(6, DayOfWeek.SUNDAY, "21:00", "22:00")), 1);

        assertThat(count(c, DayOfWeek.SUNDAY, 8)).isEqualTo(1);
        assertThat(count(c, DayOfWeek.SUNDAY, 21)).isEqualTo(1);
    }

    /** Short: fewer couriers than the minimum. */
    @Test
    void shortHoursAreBelowTheMinimum() {
        CourierCoverage c = CourierCoverage.of(List.of(slot(6, DayOfWeek.MONDAY, "12:00", "14:00"),
                slot(9, DayOfWeek.MONDAY, "13:00", "14:00")), 2);

        assertThat(c.isShort(DayOfWeek.MONDAY, 12)).isTrue();   // 1 < 2
        assertThat(c.isShort(DayOfWeek.MONDAY, 13)).isFalse();  // 2 = 2
        assertThat(c.shortHours()).isEqualTo(7 * 14 - 1);
        assertThat(CourierCoverage.of(List.of(), 0).shortHours()).isZero();
    }
}
