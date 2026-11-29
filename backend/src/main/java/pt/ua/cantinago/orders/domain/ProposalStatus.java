package pt.ua.cantinago.orders.domain;

public enum ProposalStatus {
    ACTIVE,
    ACCEPTED,
    REFUSED,
    /** BR17: no answer in time. */
    EXPIRED
}
