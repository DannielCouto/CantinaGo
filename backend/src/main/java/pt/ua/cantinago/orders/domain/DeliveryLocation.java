package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** Where an order is delivered (US3.1, US8.1): a building and room, or an address with coordinates. */
@Embeddable
public class DeliveryLocation {

    @Enumerated(EnumType.STRING)
    @Column(name = "location_kind")
    private LocationKind kind;

    private Long buildingId;
    private String buildingName;
    private String room;
    private String address;
    private double latitude;
    private double longitude;

    protected DeliveryLocation() {
        // JPA
    }

    public static DeliveryLocation campus(long buildingId, String buildingName, String room, double lat, double lon) {
        DeliveryLocation l = new DeliveryLocation();
        l.kind = LocationKind.CAMPUS;
        l.buildingId = buildingId;
        l.buildingName = buildingName;
        l.room = room;
        l.latitude = lat;
        l.longitude = lon;
        return l;
    }

    public static DeliveryLocation address(String address, double lat, double lon) {
        DeliveryLocation l = new DeliveryLocation();
        l.kind = LocationKind.ADDRESS;
        l.address = address;
        l.latitude = lat;
        l.longitude = lon;
        return l;
    }

    /** "Edifício 4 — DETI, 4.2.15" or the address. */
    public String describe() {
        return kind == LocationKind.CAMPUS ? buildingName + ", " + room : address;
    }

    public LocationKind getKind() {
        return kind;
    }

    public Long getBuildingId() {
        return buildingId;
    }

    public String getBuildingName() {
        return buildingName;
    }

    public String getRoom() {
        return room;
    }

    public String getAddress() {
        return address;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }
}
