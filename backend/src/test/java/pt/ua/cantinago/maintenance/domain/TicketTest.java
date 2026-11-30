package pt.ua.cantinago.maintenance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** BR9 (written test-first) and the ticket lifecycle of US7.10/US7.11. */
class TicketTest {

    private static final Instant TEN = Instant.parse("2026-11-24T10:00:00Z");
    private static final Duration NORMAL = Duration.ofHours(24);
    private static final Duration CRITICAL = Duration.ofHours(4);

    private static Ticket open(Severity severity) {
        return Ticket.open(7L, "EB-07", severity, "travões", TicketSource.OPERATOR, TEN, NORMAL, CRITICAL);
    }

    /** BR9: opened at 10:00, a normal ticket is due at 10:00 the next day and a critical one at 14:00. */
    @ParameterizedTest(name = "{0} -> due {1}")
    @CsvSource({"NORMAL, 2026-11-25T10:00:00Z", "CRITICAL, 2026-11-24T14:00:00Z"})
    void br9DeadlineDependsOnSeverity(Severity severity, Instant due) {
        assertThat(open(severity).getSlaDeadline()).isEqualTo(due);
    }

    @Test
    void br9DeadlinesComeFromTheRules() {
        Ticket t = Ticket.open(7L, "EB-07", Severity.CRITICAL, "bateria", TicketSource.OPERATOR, TEN, NORMAL,
                Duration.ofHours(2));

        assertThat(t.getSlaDeadline()).isEqualTo(Instant.parse("2026-11-24T12:00:00Z"));
    }

    /** C5: a critical ticket closed after 5 hours missed its 4-hour SLA; at exactly 4 hours it did not. */
    @ParameterizedTest(name = "now {0} -> overdue={1}")
    @CsvSource({
        "2026-11-24T13:59:59Z, false",
        "2026-11-24T14:00:00Z, false",
        "2026-11-24T14:00:01Z, true"
    })
    void overdueOnlyAfterTheDeadline(Instant now, boolean overdue) {
        assertThat(open(Severity.CRITICAL).isOverdueAt(now)).isEqualTo(overdue);
    }

    @Test
    void aClosedTicketIsJudgedByItsClosingTime() {
        Ticket t = open(Severity.CRITICAL);
        t.assign(3L);
        t.close(3L, "troca de bateria", TEN.plus(Duration.ofHours(5)));

        assertThat(t.isOverdueAt(TEN.plus(Duration.ofDays(3)))).isTrue();
        assertThat(t.repairTime()).isEqualTo(Duration.ofHours(5));
    }

    @Test
    void closingRecordsTheIntervention() {
        Ticket t = open(Severity.NORMAL);
        t.assign(3L);

        t.close(3L, "troca de bateria", TEN.plus(Duration.ofHours(2)));

        assertThat(t.getStatus()).isEqualTo(TicketStatus.CLOSED);
        assertThat(t.getIntervention()).isEqualTo("troca de bateria");
        assertThat(t.repairTime()).isEqualTo(Duration.ofHours(2));
    }

    @Test
    void onlyTheAssignedTechnicianCloses() {
        Ticket t = open(Severity.NORMAL);
        t.assign(3L);

        assertThatThrownBy(() -> t.close(4L, "x", TEN)).isInstanceOf(TicketNotYoursException.class);
        assertThat(t.getStatus()).isEqualTo(TicketStatus.ASSIGNED);
    }

    @Test
    void anUnassignedTicketCannotBeClosed() {
        assertThatThrownBy(() -> open(Severity.NORMAL).close(3L, "x", TEN))
                .isInstanceOf(TicketNotYoursException.class);
    }

    @Test
    void aClosedTicketCannotBeReassignedOrClosedAgain() {
        Ticket t = open(Severity.NORMAL);
        t.assign(3L);
        t.close(3L, "x", TEN);

        assertThatThrownBy(() -> t.assign(4L)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> t.close(3L, "x", TEN)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reassigningMovesTheTicket() {
        Ticket t = open(Severity.NORMAL);
        t.assign(3L);
        t.assign(4L);

        assertThat(t.getTechnicianId()).isEqualTo(4L);
    }

    @ParameterizedTest(name = "fault \"{0}\" -> {1}")
    @CsvSource({
        "battery,        CRITICAL",
        "Bateria fraca,  CRITICAL",
        "brakes,         CRITICAL",
        "travões gastos, CRITICAL",
        "tyre,           NORMAL",
        "luz fundida,    NORMAL"
    })
    void severityOfAFaultReport(String fault, Severity expected) {
        assertThat(Severity.ofFault(fault)).isEqualTo(expected);
    }
}
