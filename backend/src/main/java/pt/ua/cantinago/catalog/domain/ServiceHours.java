package pt.ua.cantinago.catalog.domain;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.List;

/** BR16: a point of sale serves on weekdays, within one of its windows (local time). */
public record ServiceHours(List<ServiceWindow> windows) {

    public ServiceHours {
        windows = List.copyOf(windows);
    }

    public boolean isOpenAt(LocalDateTime at) {
        DayOfWeek day = at.getDayOfWeek();
        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
            return false;
        }
        return windows.stream().anyMatch(w -> w.contains(at.toLocalTime()));
    }
}
