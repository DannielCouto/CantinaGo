package pt.ua.cantinago.orders.domain;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

/** US5.2: a stretch of free time on a day of the week, on the quarter hour and within the day. */
public record WeeklySlot(DayOfWeek day, LocalTime start, LocalTime end) {

    public static final int MAX_PER_WEEK = 20;

    public WeeklySlot {
        if (day == null || start == null || end == null) {
            throw new IllegalArgumentException("A free-time slot needs a day, a start and an end");
        }
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("On " + day + ", " + start + " is not before " + end);
        }
        if (!onQuarter(start) || !onQuarter(end)) {
            throw new IllegalArgumentException("On " + day + ", times go in quarters of an hour");
        }
    }

    private static boolean onQuarter(LocalTime t) {
        return t.getMinute() % 15 == 0 && t.getSecond() == 0 && t.getNano() == 0;
    }

    /** A week has at most {@value #MAX_PER_WEEK} slots, and slots of one day do not overlap (touching is fine). */
    public static void checkWeek(List<WeeklySlot> week) {
        if (week.size() > MAX_PER_WEEK) {
            throw new IllegalArgumentException("At most " + MAX_PER_WEEK + " free-time slots a week");
        }
        List<WeeklySlot> sorted = week.stream()
                .sorted(Comparator.comparing(WeeklySlot::day).thenComparing(WeeklySlot::start))
                .toList();
        for (int i = 1; i < sorted.size(); i++) {
            WeeklySlot prev = sorted.get(i - 1);
            WeeklySlot next = sorted.get(i);
            if (prev.day() == next.day() && next.start().isBefore(prev.end())) {
                throw new IllegalArgumentException("On " + next.day() + ", " + prev.start() + "–" + prev.end()
                        + " overlaps " + next.start() + "–" + next.end());
            }
        }
    }
}
