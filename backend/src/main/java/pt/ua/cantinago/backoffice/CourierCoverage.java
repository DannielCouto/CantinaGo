package pt.ua.cantinago.backoffice;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * US5.3: how many couriers are expected in each hour of the week, from their free time. A courier counts in
 * an hour only when their free time covers all of it (touching slots joined), so shortages are not hidden.
 */
public record CourierCoverage(int minimum, List<Integer> hours, List<Day> days) {

    public static final int FIRST_HOUR = 8;
    public static final int LAST_HOUR = 21;

    public record Day(DayOfWeek day, List<Integer> counts) {}

    public static CourierCoverage of(List<CourierSlot> slots, int minimum) {
        List<Integer> hours = IntStream.rangeClosed(FIRST_HOUR, LAST_HOUR).boxed().toList();
        Map<DayOfWeek, Map<Long, List<CourierSlot>>> byDay = slots.stream().collect(
                Collectors.groupingBy(CourierSlot::day, Collectors.groupingBy(CourierSlot::courierId)));
        List<Day> days = Arrays.stream(DayOfWeek.values()).map(day -> {
            List<List<LocalTime[]>> couriers = byDay.getOrDefault(day, Map.of()).values().stream()
                    .map(CourierCoverage::merged).toList();
            List<Integer> counts = hours.stream()
                    .map(h -> (int) couriers.stream().filter(spans -> covers(spans, h)).count())
                    .toList();
            return new Day(day, counts);
        }).toList();
        return new CourierCoverage(minimum, hours, days);
    }

    /** One courier's slots of a day, touching ones joined. */
    private static List<LocalTime[]> merged(List<CourierSlot> slots) {
        List<CourierSlot> sorted = slots.stream().sorted(Comparator.comparing(CourierSlot::start)).toList();
        List<LocalTime[]> spans = new ArrayList<>();
        for (CourierSlot s : sorted) {
            LocalTime[] last = spans.isEmpty() ? null : spans.get(spans.size() - 1);
            if (last != null && !s.start().isAfter(last[1])) {
                if (s.end().isAfter(last[1])) {
                    last[1] = s.end();
                }
            } else {
                spans.add(new LocalTime[] {s.start(), s.end()});
            }
        }
        return spans;
    }

    private static boolean covers(List<LocalTime[]> spans, int hour) {
        LocalTime from = LocalTime.of(hour, 0);
        LocalTime to = from.plusHours(1);
        return spans.stream().anyMatch(s -> !s[0].isAfter(from) && !s[1].isBefore(to));
    }

    public boolean isShort(DayOfWeek day, int hour) {
        return count(day, hour) < minimum;
    }

    /** How many hours of the week have fewer couriers than the minimum. */
    public int shortHours() {
        return (int) days.stream().flatMap(d -> d.counts().stream()).filter(c -> c < minimum).count();
    }

    private int count(DayOfWeek day, int hour) {
        return days.get(day.getValue() - 1).counts().get(hours.indexOf(hour));
    }
}
