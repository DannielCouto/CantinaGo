package pt.ua.cantinago.maintenance.domain;

/** Who opened the ticket: the operator (US7.10), a courier (US7.2) or the telemetry (BR12). */
public enum TicketSource {
    OPERATOR,
    COURIER,
    TELEMETRY
}
