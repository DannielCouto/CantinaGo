package pt.ua.cantinago.rentals.domain;

public enum RentalStatus {
    ACTIVE,
    ENDED,
    /** US7.2: a fault reported in the first minutes cancels the use at no cost. */
    CANCELLED
}
