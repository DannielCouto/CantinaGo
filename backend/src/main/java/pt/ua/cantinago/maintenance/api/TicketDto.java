package pt.ua.cantinago.maintenance.api;

import java.time.Instant;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.Ticket;
import pt.ua.cantinago.maintenance.domain.TicketSource;
import pt.ua.cantinago.maintenance.domain.TicketStatus;

/** A ticket with its SLA state at {@code now} (US7.3: overdue tickets are highlighted). */
public record TicketDto(Long id, String ebikeCode, Severity severity, String description, TicketSource source,
        Instant openedAt, Instant slaDeadline, Long technicianId, TicketStatus status, Instant closedAt,
        String intervention, Long repairMinutes, boolean overdue) {

    static TicketDto from(Ticket t, Instant now) {
        return new TicketDto(t.getId(), t.getEbikeCode(), t.getSeverity(), t.getDescription(), t.getSource(),
                t.getOpenedAt(), t.getSlaDeadline(), t.getTechnicianId(), t.getStatus(), t.getClosedAt(),
                t.getIntervention(), t.repairTime() == null ? null : t.repairTime().toMinutes(), t.isOverdueAt(now));
    }
}
