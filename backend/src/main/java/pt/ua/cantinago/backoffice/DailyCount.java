package pt.ua.cantinago.backoffice;

import java.time.LocalDate;

/** How many of something happened on a calendar day. */
public record DailyCount(LocalDate date, long count) {}
