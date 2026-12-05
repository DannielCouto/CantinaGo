package pt.ua.cantinago.rentals;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import pt.ua.cantinago.backoffice.DailyCount;
import pt.ua.cantinago.backoffice.RentalStats;
import pt.ua.cantinago.backoffice.RentalStatsSource;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.RentalRepository;

/**
 * US11.3: e-bike uses for the fleet indicators. Minutes in use count only the part of each use inside
 * the period (a use still running counts up to its end); a use belongs to the day it started on.
 */
@Component
public class RentalUsageStats implements RentalStatsSource {

    private final RentalRepository rentals;

    public RentalUsageStats(RentalRepository rentals) {
        this.rentals = rentals;
    }

    @Override
    public RentalStats rentalStats(Instant from, Instant to, ZoneId zone) {
        List<Rental> overlapping = rentals.findOverlapping(from, to);
        long secondsInUse = overlapping.stream().mapToLong(r -> secondsWithin(r, from, to)).sum();
        List<Rental> started = overlapping.stream()
                .filter(r -> !r.getStartedAt().isBefore(from) && r.getStartedAt().isBefore(to))
                .toList();
        Map<LocalDate, Long> byDay = started.stream()
                .collect(Collectors.groupingBy(r -> LocalDate.ofInstant(r.getStartedAt(), zone), Collectors.counting()));
        return new RentalStats(started.size(), secondsInUse / 60, perDay(from, to, zone, byDay::get));
    }

    private static long secondsWithin(Rental r, Instant from, Instant to) {
        Instant start = r.getStartedAt().isAfter(from) ? r.getStartedAt() : from;
        Instant end = r.getEndedAt() == null || r.getEndedAt().isAfter(to) ? to : r.getEndedAt();
        return end.isAfter(start) ? Duration.between(start, end).toSeconds() : 0;
    }

    private static List<DailyCount> perDay(Instant from, Instant to, ZoneId zone, Function<LocalDate, Long> count) {
        List<DailyCount> days = new ArrayList<>();
        if (!to.isAfter(from)) {
            return days;
        }
        LocalDate last = LocalDate.ofInstant(to.minusNanos(1), zone);
        for (LocalDate d = LocalDate.ofInstant(from, zone); !d.isAfter(last); d = d.plusDays(1)) {
            Long n = count.apply(d);
            days.add(new DailyCount(d, n == null ? 0 : n));
        }
        return days;
    }
}
