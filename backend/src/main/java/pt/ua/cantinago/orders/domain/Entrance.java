package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** SCRUM-52: where a building is entered, and how to recognise it. */
@Embeddable
public record Entrance(
        @Column(name = "entrance_latitude") double latitude,
        @Column(name = "entrance_longitude") double longitude,
        @Column(name = "entrance_note") String note) {}
