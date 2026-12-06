package pt.ua.cantinago.orders.domain;

import java.time.Duration;

/**
 * SCRUM-48 (US6.2): when two orders can go in one trip. They are for the same destination (within
 * {@link #MAX_METRES}) and due about the same time (within {@link #MAX_GAP}).
 */
public final class TripGroup {

    /** Two rooms of a building, or two doors of a street, are one stop. */
    public static final long MAX_METRES = 200;

    /** Further apart, one of the customers would wait too long or get a cold meal. */
    public static final Duration MAX_GAP = Duration.ofMinutes(15);

    private TripGroup() {}

    public static boolean sameTrip(Order a, Order b) {
        DeliveryLocation x = a.getLocation();
        DeliveryLocation y = b.getLocation();
        // Rounded to the metre, so the boundary is not decided by floating-point noise.
        long metres = Math.round(
                Geo.distanceKm(x.getLatitude(), x.getLongitude(), y.getLatitude(), y.getLongitude()) * 1000);
        Duration gap = Duration.between(a.getDeliverAt(), b.getDeliverAt()).abs();
        return metres <= MAX_METRES && gap.compareTo(MAX_GAP) <= 0;
    }
}
