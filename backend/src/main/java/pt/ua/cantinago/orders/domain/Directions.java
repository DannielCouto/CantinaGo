package pt.ua.cantinago.orders.domain;

/** SCRUM-52 (US8.2): the point the courier rides to and, on campus, how to find the entrance. */
public record Directions(double latitude, double longitude, String note) {}
