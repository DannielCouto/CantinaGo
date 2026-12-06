package pt.ua.cantinago.orders.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import pt.ua.cantinago.orders.domain.Directions;
import pt.ua.cantinago.orders.domain.Incident;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderLine;
import pt.ua.cantinago.orders.domain.OrderStatus;

/**
 * The courier's view: who ordered (SCRUM-583) and the pickup QR token (US4.3), never the customer's
 * delivery code (US3.7).
 */
public record CourierOrderDto(Long id, String vendorName, String customerName, OrderStatus status, List<OrderLine> lines,
        String location, double latitude, double longitude, Instant deliverAt, BigDecimal fee, BigDecimal tip, String pickupToken,
        Incident incident, Directions directions) {

    /** {@code directions}: SCRUM-52, up to the entrance of the building. */
    static CourierOrderDto from(Order o, String customerName, Directions directions) {
        return new CourierOrderDto(o.getId(), o.getVendorName(), customerName, o.getStatus(), o.getLines(),
                o.getLocation().describe(), o.getLocation().getLatitude(), o.getLocation().getLongitude(), o.getDeliverAt(), o.getDeliveryFee(),
                o.getTip(), o.getPickupToken(), o.getIncident(), directions);
    }
}
