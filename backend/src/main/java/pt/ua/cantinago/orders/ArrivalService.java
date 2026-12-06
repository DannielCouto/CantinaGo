package pt.ua.cantinago.orders;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import pt.ua.cantinago.orders.domain.Arrival;
import pt.ua.cantinago.orders.domain.GeoPoint;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderStatus;

/** SCRUM-39 (US3.6): tells the customer when the courier is about to arrive, from the e-bike's telemetry. */
@Service
public class ArrivalService {

    private final CourierBikes bikes;
    private final Clock clock;

    public ArrivalService(CourierBikes bikes, Clock clock) {
        this.bikes = bikes;
        this.clock = clock;
    }

    /**
     * Only once picked up, and from a position reported since: before that (or at the station where the
     * use started) a courier near the door is not yet bringing the meal.
     */
    public boolean isArriving(Order order) {
        if (order.getStatus() != OrderStatus.PICKED_UP || order.getCourierId() == null) {
            return false;
        }
        GeoPoint to = new GeoPoint(order.getLocation().getLatitude(), order.getLocation().getLongitude());
        Instant pickedUp = order.getPickedUpAt();
        return bikes.bikeInUse(order.getCourierId())
                .filter(b -> b.latitude() != null && b.longitude() != null)
                .filter(b -> pickedUp == null || (b.positionAt() != null && !b.positionAt().isBefore(pickedUp)))
                .map(b -> Arrival.isArriving(new GeoPoint(b.latitude(), b.longitude()), b.positionAt(), to,
                        clock.instant()))
                .orElse(false);
    }
}
