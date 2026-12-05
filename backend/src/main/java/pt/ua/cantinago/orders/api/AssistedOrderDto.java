package pt.ua.cantinago.orders.api;

import java.math.BigDecimal;
import java.time.Instant;
import pt.ua.cantinago.orders.domain.Incident;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderStatus;

/** What the assistance sees of an order (SCRUM-62): whose it is and how to reach them, but not the delivery code. */
public record AssistedOrderDto(Long id, String vendorName, OrderStatus status, String customerName,
        String customerEmail, String courierName, String location, Instant deliverAt, BigDecimal total,
        Incident incident) {

    static AssistedOrderDto from(Order o, String customerName, String customerEmail, String courierName) {
        return new AssistedOrderDto(o.getId(), o.getVendorName(), o.getStatus(), customerName, customerEmail,
                courierName, o.getLocation().describe(), o.getDeliverAt(), o.total(), o.getIncident());
    }
}
