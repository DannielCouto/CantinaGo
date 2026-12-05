package pt.ua.cantinago.backoffice;

import java.time.Instant;

/** US11.3, BR9: a maintenance ticket closed after its SLA deadline. */
public record LateTicket(long id, String ebikeCode, String severity, Instant openedAt, Instant slaDeadline,
        Instant closedAt) {}
