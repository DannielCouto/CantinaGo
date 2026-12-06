package pt.ua.cantinago.orders.domain;

import java.time.Duration;
import java.time.Instant;

/** SCRUM-39 (US3.6): when to tell the customer the courier is arriving. */
public final class Arrival {

    /** Close enough for the customer to come to the door. */
    public static final int NEAR_METRES = 300;

    /** An older position may no longer be where the courier is. */
    public static final Duration FRESH = Duration.ofMinutes(2);

    private Arrival() {}

    /**
     * The e-bike was seen at most {@link #NEAR_METRES} from the delivery point, to the metre, at most
     * {@link #FRESH} ago.
     */
    public static boolean isArriving(GeoPoint bike, Instant seenAt, GeoPoint to, Instant now) {
        if (bike == null || seenAt == null || seenAt.isBefore(now.minus(FRESH))) {
            return false;
        }
        return Math.round(bike.distanceKm(to) * 1000) <= NEAR_METRES;
    }
}
