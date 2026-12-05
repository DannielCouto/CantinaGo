package pt.ua.cantinago.orders.domain;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** US9.3: what a payout covers, a week from Monday or a month from the 1st, in Lisbon days. */
public record PayoutPeriod(Kind kind, LocalDate start, LocalDate end) {

    public static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");

    public enum Kind { WEEK, MONTH }

    public static PayoutPeriod of(Kind kind, LocalDate start) {
        return switch (kind) {
            case WEEK -> {
                if (start.getDayOfWeek() != DayOfWeek.MONDAY) {
                    throw new IllegalArgumentException("A weekly payout starts on a Monday, not on " + start);
                }
                yield new PayoutPeriod(kind, start, start.plusDays(6));
            }
            case MONTH -> {
                if (start.getDayOfMonth() != 1) {
                    throw new IllegalArgumentException("A monthly payout starts on the 1st, not on " + start);
                }
                yield new PayoutPeriod(kind, start, start.plusMonths(1).minusDays(1));
            }
        };
    }

    /** Only a period whose last day is over can be paid, or its last deliveries would be left out. */
    public boolean isOverOn(LocalDate today) {
        return end.isBefore(today);
    }

    /** First instant of the period. */
    public Instant from() {
        return start.atStartOfDay(LISBON).toInstant();
    }

    /** First instant after the period. */
    public Instant until() {
        return end.plusDays(1).atStartOfDay(LISBON).toInstant();
    }
}
