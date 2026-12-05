package pt.ua.cantinago.orders.domain;

/** A position on the map. */
public record GeoPoint(double latitude, double longitude) {

    public double distanceKm(GeoPoint other) {
        return Geo.distanceKm(latitude, longitude, other.latitude, other.longitude);
    }
}
