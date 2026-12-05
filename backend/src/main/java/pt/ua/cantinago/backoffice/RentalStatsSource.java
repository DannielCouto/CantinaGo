package pt.ua.cantinago.backoffice;

import java.time.Instant;
import java.time.ZoneId;

/** US11.3: usage figures for {@code [from, to)}, days counted in {@code zone}; provided by rentals. */
public interface RentalStatsSource {

    RentalStats rentalStats(Instant from, Instant to, ZoneId zone);
}
