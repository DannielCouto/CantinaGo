package pt.ua.cantinago.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.backoffice.LateTicket;
import pt.ua.cantinago.backoffice.RepairStats;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.Ticket;
import pt.ua.cantinago.maintenance.domain.TicketRepository;
import pt.ua.cantinago.maintenance.domain.TicketSource;

/** US11.3, BR9: tickets closed within the SLA (24 h normal, 4 h critical), repair times, the late ones. */
class TicketRepairStatsTest {

    private static final Instant FROM = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-20T18:00:00Z");
    private static final Instant TEN = Instant.parse("2026-12-03T10:00:00Z");

    private final TicketRepository repository = mock(TicketRepository.class);
    private final TicketRepairStats stats = new TicketRepairStats(repository);
    private long nextId = 1;

    private Ticket closed(String code, Severity severity, Duration after) {
        Ticket t = Ticket.open(7L, code, severity, "avaria", TicketSource.OPERATOR, TEN, Duration.ofHours(24),
                Duration.ofHours(4));
        ReflectionTestUtils.setField(t, "id", nextId++);
        t.assign(30L);
        t.close(30L, "reparada", TEN.plus(after));
        return t;
    }

    private RepairStats statsFor(Ticket... closedInPeriod) {
        when(repository.findByClosedAtGreaterThanEqualAndClosedAtLessThan(FROM, TO)).thenReturn(List.of(closedInPeriod));
        return stats.repairStats(FROM, TO);
    }

    @Test
    void ticketClosedAtTheDeadlineIsWithinSla() {
        RepairStats s = statsFor(closed("EB-01", Severity.CRITICAL, Duration.ofHours(4)));

        assertThat(s.ticketsClosed()).isEqualTo(1);
        assertThat(s.ticketsWithinSla()).isEqualTo(1);
        assertThat(s.lateTickets()).isEmpty();
    }

    @Test
    void ticketClosedAMinuteLateIsLate() {
        RepairStats s = statsFor(closed("EB-01", Severity.CRITICAL, Duration.ofMinutes(241)));

        assertThat(s.ticketsWithinSla()).isZero();
        assertThat(s.lateTickets()).containsExactly(new LateTicket(1, "EB-01", "CRITICAL", TEN,
                TEN.plus(Duration.ofHours(4)), TEN.plus(Duration.ofMinutes(241))));
    }

    @Test
    void normalTicketHasADayBeforeItIsLate() {
        RepairStats s = statsFor(closed("EB-02", Severity.NORMAL, Duration.ofHours(24)),
                closed("EB-03", Severity.NORMAL, Duration.ofMinutes(24 * 60 + 1)));

        assertThat(s.ticketsWithinSla()).isEqualTo(1);
        assertThat(s.lateTickets()).extracting(LateTicket::ebikeCode).containsExactly("EB-03");
    }

    @Test
    void repairTimeAverageAndMax() {
        RepairStats s = statsFor(closed("EB-01", Severity.NORMAL, Duration.ofMinutes(60)),
                closed("EB-02", Severity.NORMAL, Duration.ofMinutes(120)),
                closed("EB-03", Severity.NORMAL, Duration.ofMinutes(300)));

        assertThat(s.ticketsClosed()).isEqualTo(3);
        assertThat(s.averageRepairMinutes()).isEqualTo(160.0);
        assertThat(s.maxRepairMinutes()).isEqualTo(300L);
    }

    @Test
    void lateTicketsCriticalFirstThenMostLate() {
        RepairStats s = statsFor(closed("EB-N3", Severity.NORMAL, Duration.ofHours(27)),
                closed("EB-C1", Severity.CRITICAL, Duration.ofHours(5)),
                closed("EB-C2", Severity.CRITICAL, Duration.ofHours(6)));

        assertThat(s.lateTickets()).extracting(LateTicket::ebikeCode).containsExactly("EB-C2", "EB-C1", "EB-N3");
    }

    @Test
    void noTicketsMeansNullAverages() {
        RepairStats s = statsFor();

        assertThat(s.ticketsClosed()).isZero();
        assertThat(s.averageRepairMinutes()).isNull();
        assertThat(s.maxRepairMinutes()).isNull();
        assertThat(s.lateTickets()).isEmpty();
    }
}
