package pt.ua.cantinago.orders.domain;

/** A customer's problem report, until the assistance decides it (SCRUM-61). */
public enum ProblemStatus {
    PENDING,
    APPROVED,
    REJECTED
}
