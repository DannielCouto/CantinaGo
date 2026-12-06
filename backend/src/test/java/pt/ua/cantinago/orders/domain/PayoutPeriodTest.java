package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** US9.3: payout periods, a week from Monday or a month from the 1st, Lisbon calendar. */
class PayoutPeriodTest {

    @Test
    void aWeekRunsMondayToSunday() {
        PayoutPeriod week = PayoutPeriod.of(PayoutPeriod.Kind.WEEK, LocalDate.parse("2026-11-23"));

        assertThat(week.end()).isEqualTo(LocalDate.parse("2026-11-29"));
    }

    @Test
    void aMonthRunsToItsLastDay() {
        assertThat(PayoutPeriod.of(PayoutPeriod.Kind.MONTH, LocalDate.parse("2026-02-01")).end())
                .isEqualTo(LocalDate.parse("2026-02-28"));
        assertThat(PayoutPeriod.of(PayoutPeriod.Kind.MONTH, LocalDate.parse("2026-11-01")).end())
                .isEqualTo(LocalDate.parse("2026-11-30"));
    }

    @ParameterizedTest
    @CsvSource({"WEEK, 2026-11-24", "WEEK, 2026-11-22", "MONTH, 2026-11-02", "MONTH, 2026-10-31"})
    void startMustBeAMondayOrTheFirst(PayoutPeriod.Kind kind, LocalDate start) {
        assertThatThrownBy(() -> PayoutPeriod.of(kind, start)).isInstanceOf(IllegalArgumentException.class);
    }

    /** Only a period that is over can be paid: its last day is before today. */
    @ParameterizedTest(name = "today {0} → over {1}")
    @CsvSource({"2026-11-30, true", "2026-11-29, false", "2026-11-23, false"})
    void isOverOnlyAfterItsLastDay(LocalDate today, boolean over) {
        PayoutPeriod week = PayoutPeriod.of(PayoutPeriod.Kind.WEEK, LocalDate.parse("2026-11-23"));

        assertThat(week.isOverOn(today)).isEqualTo(over);
    }

    /** Lisbon days: 23:30 on Sunday in winter is 23:30 UTC, still in the week; 00:00 Monday is not. */
    @Test
    void boundsAreLisbonMidnights() {
        PayoutPeriod week = PayoutPeriod.of(PayoutPeriod.Kind.WEEK, LocalDate.parse("2026-11-23"));

        assertThat(week.from()).isEqualTo(Instant.parse("2026-11-23T00:00:00Z"));
        assertThat(week.until()).isEqualTo(Instant.parse("2026-11-30T00:00:00Z"));
        PayoutPeriod july = PayoutPeriod.of(PayoutPeriod.Kind.MONTH, LocalDate.parse("2026-07-01"));
        assertThat(july.from()).isEqualTo(Instant.parse("2026-06-30T23:00:00Z")); // summer time
        assertThat(july.until()).isEqualTo(Instant.parse("2026-07-31T23:00:00Z"));
    }
}
