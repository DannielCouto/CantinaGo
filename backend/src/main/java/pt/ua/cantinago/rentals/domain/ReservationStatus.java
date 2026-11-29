package pt.ua.cantinago.rentals.domain;

public enum ReservationStatus {
    ACTIVE,
    CANCELLED,
    EXPIRED,
    /** The courier unlocked the reserved bike: the reservation became a rental. */
    CONVERTED
}
