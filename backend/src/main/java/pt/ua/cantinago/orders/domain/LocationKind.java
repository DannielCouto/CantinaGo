package pt.ua.cantinago.orders.domain;

/** BR13: where the order goes decides the fee. */
public enum LocationKind {
    /** A building and room on campus (US8.1). */
    CAMPUS,
    /** An address in the surrounding zone (BR10). */
    ADDRESS
}
