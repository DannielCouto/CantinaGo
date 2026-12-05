package pt.ua.cantinago.backoffice;

import java.time.DayOfWeek;
import java.time.LocalTime;

/** US5.3: a stretch of a courier's weekly free time (SCRUM-45), as backoffice sees it. */
public record CourierSlot(long courierId, DayOfWeek day, LocalTime start, LocalTime end) {}
