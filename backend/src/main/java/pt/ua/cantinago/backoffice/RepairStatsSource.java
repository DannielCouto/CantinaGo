package pt.ua.cantinago.backoffice;

import java.time.Instant;

/** US11.3: repair figures for tickets closed in {@code [from, to)}, provided by maintenance. */
public interface RepairStatsSource {

    RepairStats repairStats(Instant from, Instant to);
}
