package pt.ua.cantinago.backoffice;

import java.util.List;

/** US11.3: e-bike uses started in a period, minutes in use within it, and uses per day. */
public record RentalStats(long rentals, long minutesInUse, List<DailyCount> perDay) {}
