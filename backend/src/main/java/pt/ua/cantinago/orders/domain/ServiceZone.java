package pt.ua.cantinago.orders.domain;

import pt.ua.cantinago.backoffice.OrderRules;

/** BR10: the delivery address must be within the service radius of the campus centre. */
public final class ServiceZone {

    /** Floating-point slack so a point at exactly the radius counts as inside. */
    private static final double EPSILON_KM = 1e-6;

    private ServiceZone() {}

    public static boolean contains(OrderRules rules, double lat, double lon) {
        double d = Geo.distanceKm(rules.campusLatitude(), rules.campusLongitude(), lat, lon);
        return d <= rules.serviceRadiusKm().doubleValue() + EPSILON_KM;
    }
}
