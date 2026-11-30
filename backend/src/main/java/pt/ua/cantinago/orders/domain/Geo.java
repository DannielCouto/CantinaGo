package pt.ua.cantinago.orders.domain;

/** Great-circle distances (haversine) on a spherical Earth. */
public final class Geo {

    private static final double EARTH_RADIUS_KM = 6371.0;

    private Geo() {}

    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(a));
    }

    /** The point {@code km} north of the given one (used to build boundary cases). */
    public static double[] pointAtDistanceNorth(double lat, double lon, double km) {
        return new double[] {lat + Math.toDegrees(km / EARTH_RADIUS_KM), lon};
    }
}
