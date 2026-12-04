package pt.ua.cantinago.catalog.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** BR16: a point of sale serves on weekdays, within one of its windows (local time). */
public record ServiceHours(List<ServiceWindow> windows) {

    public ServiceHours {
        windows = List.copyOf(windows);
    }

    public boolean isOpenAt(LocalDateTime at) {
        return isServiceDay(at.toLocalDate()) && windows.stream().anyMatch(w -> w.contains(at.toLocalTime()));
    }

    /** Whether, at {@code now}, there is still service to come (or going on) on that day. */
    public boolean stillServesOn(LocalDate date, LocalDateTime now) {
        return isServiceDay(date) && windows.stream().anyMatch(w -> !date.atTime(w.closesAt()).isBefore(now));
    }

    private static boolean isServiceDay(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY;
    }
}
