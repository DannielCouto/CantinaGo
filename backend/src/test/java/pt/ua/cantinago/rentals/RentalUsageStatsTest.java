package pt.ua.cantinago.rentals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import pt.ua.cantinago.backoffice.DailyCount;
import pt.ua.cantinago.backoffice.RentalStats;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.RentalRepository;

/** US11.3: minutes in use within the period, uses started in it, and uses per Lisbon day. */
class RentalUsageStatsTest {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
    private static final Instant FROM = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-20T18:00:00Z");

    private final RentalRepository repository = mock(RentalRepository.class);
    private final RentalUsageStats stats = new RentalUsageStats(repository);

    private static Rental ended(String start, String end) {
        Rental r = new Rental(5L, 7L, "EB-07", 3L, Instant.parse(start), 120);
        r.end(3L, Instant.parse(end));
        return r;
    }

    private static Rental active(Instant start) {
        return new Rental(5L, 7L, "EB-07", 3L, start, 120);
    }

    private RentalStats statsFor(Instant from, Instant to, Rental... overlapping) {
        when(repository.findOverlapping(from, to)).thenReturn(List.of(overlapping));
        return stats.rentalStats(from, to, LISBON);
    }

    @Test
    void minutesInUseSumsTheRentals() {
        RentalStats s = statsFor(FROM, TO, ended("2026-12-02T10:00:00Z", "2026-12-02T10:30:00Z"),
                ended("2026-12-03T10:00:00Z", "2026-12-03T10:45:00Z"));

        assertThat(s.minutesInUse()).isEqualTo(75);
        assertThat(s.rentals()).isEqualTo(2);
    }

    @Test
    void rentalAcrossMonthStartIsClipped() {
        RentalStats s = statsFor(FROM, TO, ended("2026-11-30T23:40:00Z", "2026-12-01T00:20:00Z"));

        assertThat(s.minutesInUse()).isEqualTo(20);
        assertThat(s.rentals()).isZero();
    }

    @Test
    void activeRentalCountsUntilTheEndOfThePeriod() {
        RentalStats s = statsFor(FROM, TO, active(TO.minusSeconds(1200)));

        assertThat(s.minutesInUse()).isEqualTo(20);
        assertThat(s.rentals()).isEqualTo(1);
    }

    @Test
    void secondsAreAddedUpBeforeRoundingDown() {
        RentalStats s = statsFor(FROM, TO, ended("2026-12-02T10:00:00Z", "2026-12-02T10:00:40Z"),
                ended("2026-12-02T11:00:00Z", "2026-12-02T11:00:40Z"));

        assertThat(s.minutesInUse()).isEqualTo(1);
    }

    @Test
    void perDayCoversEveryDayOfThePeriod() {
        Instant to = Instant.parse("2026-12-03T10:00:00Z");

        RentalStats s = statsFor(FROM, to, ended("2026-12-01T09:00:00Z", "2026-12-01T09:10:00Z"),
                ended("2026-12-01T12:00:00Z", "2026-12-01T12:10:00Z"),
                ended("2026-12-03T08:00:00Z", "2026-12-03T08:10:00Z"));

        assertThat(s.perDay()).containsExactly(new DailyCount(LocalDate.of(2026, 12, 1), 2),
                new DailyCount(LocalDate.of(2026, 12, 2), 0), new DailyCount(LocalDate.of(2026, 12, 3), 1));
    }

    @Test
    void perDayUsesTheLisbonCalendar() {
        Instant from = Instant.parse("2026-06-30T23:00:00Z");
        Instant to = Instant.parse("2026-07-31T23:00:00Z");

        RentalStats s = statsFor(from, to, ended("2026-07-01T23:30:00Z", "2026-07-01T23:50:00Z"));

        assertThat(s.perDay()).hasSize(31);
        assertThat(s.perDay().get(0)).isEqualTo(new DailyCount(LocalDate.of(2026, 7, 1), 0));
        assertThat(s.perDay().get(1)).isEqualTo(new DailyCount(LocalDate.of(2026, 7, 2), 1));
        assertThat(s.perDay().get(30).date()).isEqualTo(LocalDate.of(2026, 7, 31));
    }
}
