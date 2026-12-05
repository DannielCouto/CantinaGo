package pt.ua.cantinago.accounts.domain;

/** A courier application waits for the service manager's decision (US1.2, US1.3). */
public enum CourierApplicationStatus {
    PENDING,
    APPROVED,
    REJECTED
}
