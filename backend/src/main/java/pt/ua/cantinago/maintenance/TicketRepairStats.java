package pt.ua.cantinago.maintenance;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.LongSummaryStatistics;
import org.springframework.stereotype.Component;
import pt.ua.cantinago.backoffice.LateTicket;
import pt.ua.cantinago.backoffice.RepairStats;
import pt.ua.cantinago.backoffice.RepairStatsSource;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.Ticket;
import pt.ua.cantinago.maintenance.domain.TicketRepository;

/**
 * US11.3, BR9: repair times and SLA compliance of the tickets closed in a period. A ticket closed at
 * its deadline is within the SLA ({@link Ticket#isOverdueAt}); the late ones are listed critical
 * first, then the most late first.
 */
@Component
public class TicketRepairStats implements RepairStatsSource {

    private static final Comparator<Ticket> CRITICAL_FIRST_THEN_MOST_LATE =
            Comparator.comparing((Ticket t) -> t.getSeverity() != Severity.CRITICAL)
                    .thenComparing(TicketRepairStats::delay, Comparator.reverseOrder());

    private final TicketRepository tickets;

    public TicketRepairStats(TicketRepository tickets) {
        this.tickets = tickets;
    }

    @Override
    public RepairStats repairStats(Instant from, Instant to) {
        List<Ticket> closed = tickets.findByClosedAtGreaterThanEqualAndClosedAtLessThan(from, to);
        List<Ticket> late = closed.stream()
                .filter(t -> t.isOverdueAt(t.getClosedAt()))
                .sorted(CRITICAL_FIRST_THEN_MOST_LATE)
                .toList();
        LongSummaryStatistics repairSeconds = closed.stream()
                .mapToLong(t -> t.repairTime().toSeconds())
                .summaryStatistics();
        boolean any = repairSeconds.getCount() > 0;
        return new RepairStats(closed.size(), closed.size() - late.size(),
                any ? repairSeconds.getAverage() / 60.0 : null,
                any ? repairSeconds.getMax() / 60 : null,
                late.stream().map(TicketRepairStats::toLate).toList());
    }

    private static Duration delay(Ticket t) {
        return Duration.between(t.getSlaDeadline(), t.getClosedAt());
    }

    private static LateTicket toLate(Ticket t) {
        return new LateTicket(t.getId(), t.getEbikeCode(), t.getSeverity().name(), t.getOpenedAt(),
                t.getSlaDeadline(), t.getClosedAt());
    }
}
