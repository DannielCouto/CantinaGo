package pt.ua.cantinago.maintenance.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** A maintenance ticket for an e-bike, with its SLA deadline (US7.10, US7.11, BR9). */
@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long ebikeId;
    private String ebikeCode;

    @Enumerated(EnumType.STRING)
    private Severity severity;

    private String description;

    @Enumerated(EnumType.STRING)
    private TicketSource source;

    private Instant openedAt;
    private Instant slaDeadline;
    private Long technicianId;
    private Instant closedAt;
    private String intervention;

    @Enumerated(EnumType.STRING)
    private TicketStatus status;

    protected Ticket() {
        // JPA
    }

    /** BR9: the deadline counts from the opening, by severity. */
    public static Ticket open(long ebikeId, String ebikeCode, Severity severity, String description,
            TicketSource source, Instant at, Duration normalSla, Duration criticalSla) {
        Ticket t = new Ticket();
        t.ebikeId = ebikeId;
        t.ebikeCode = ebikeCode;
        t.severity = severity;
        t.description = description;
        t.source = source;
        t.openedAt = at;
        t.slaDeadline = at.plus(severity == Severity.CRITICAL ? criticalSla : normalSla);
        t.status = TicketStatus.OPEN;
        return t;
    }

    public void assign(long technician) {
        requireNotClosed();
        technicianId = technician;
        status = TicketStatus.ASSIGNED;
    }

    public void close(long technician, String doneIntervention, Instant at) {
        requireNotClosed();
        if (!Objects.equals(technicianId, technician)) {
            throw new TicketNotYoursException(id);
        }
        intervention = doneIntervention;
        closedAt = at;
        status = TicketStatus.CLOSED;
    }

    /** Past the deadline: judged at {@code now} while open, at the closing time once closed. */
    public boolean isOverdueAt(Instant now) {
        Instant reference = closedAt != null ? closedAt : now;
        return reference.isAfter(slaDeadline);
    }

    /** Time to repair, for the fleet KPIs (US11.3). Null while open. */
    public Duration repairTime() {
        return closedAt == null ? null : Duration.between(openedAt, closedAt);
    }

    private void requireNotClosed() {
        if (status == TicketStatus.CLOSED) {
            throw new IllegalStateException("ticket " + id + " is already closed");
        }
    }

    public Long getId() {
        return id;
    }

    public long getEbikeId() {
        return ebikeId;
    }

    public String getEbikeCode() {
        return ebikeCode;
    }

    public Severity getSeverity() {
        return severity;
    }

    public String getDescription() {
        return description;
    }

    public TicketSource getSource() {
        return source;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public Instant getSlaDeadline() {
        return slaDeadline;
    }

    public Long getTechnicianId() {
        return technicianId;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public String getIntervention() {
        return intervention;
    }

    public TicketStatus getStatus() {
        return status;
    }
}
