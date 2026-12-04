package pt.ua.cantinago.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** BR16: service on weekdays, 11:30–14:30 and 19:00–21:00 (Lisbon time), both ends included. */
class ServiceHoursTest {

    private static final ServiceHours CANTEEN = new ServiceHours(List.of(
            new ServiceWindow(LocalTime.of(11, 30), LocalTime.of(14, 30)),
            new ServiceWindow(LocalTime.of(19, 0), LocalTime.of(21, 0))));

    // 2026-11-24 is a Tuesday; 2026-11-28 a Saturday.
    @ParameterizedTest(name = "{0} -> open={1}")
    @CsvSource({
        "2026-11-24T11:29, false",
        "2026-11-24T11:30, true",
        "2026-11-24T14:30, true",
        "2026-11-24T14:31, false",
        "2026-11-24T18:59, false",
        "2026-11-24T19:00, true",
        "2026-11-24T21:00, true",
        "2026-11-24T21:01, false",
        "2026-11-27T12:00, true",
        "2026-11-28T12:00, false",
        "2026-11-29T12:00, false"
    })
    void br16OpenOnWeekdaysWithinAWindow(LocalDateTime at, boolean open) {
        assertThat(CANTEEN.isOpenAt(at)).isEqualTo(open);
    }

    /** US2.1: there is a menu while the point of sale still serves that day. */
    @ParameterizedTest(name = "at {0}, for {1} -> {2}")
    @CsvSource({
        "2026-11-24T08:00, 2026-11-24, true",
        "2026-11-24T16:00, 2026-11-24, true",
        "2026-11-24T21:00, 2026-11-24, true",
        "2026-11-24T21:01, 2026-11-24, false",
        "2026-11-24T21:01, 2026-11-25, true",
        "2026-11-24T08:00, 2026-11-23, false",
        "2026-11-24T08:00, 2026-11-28, false",
        "2026-11-24T08:00, 2026-11-29, false"
    })
    void stillServesOnADay(LocalDateTime now, LocalDate date, boolean serves) {
        assertThat(CANTEEN.stillServesOn(date, now)).isEqualTo(serves);
    }

    @Test
    void aBarWithOneWindowClosesAtNight() {
        ServiceHours bar = new ServiceHours(List.of(new ServiceWindow(LocalTime.of(11, 30), LocalTime.of(14, 30))));

        assertThat(bar.isOpenAt(LocalDateTime.parse("2026-11-24T19:30"))).isFalse();
    }
}
