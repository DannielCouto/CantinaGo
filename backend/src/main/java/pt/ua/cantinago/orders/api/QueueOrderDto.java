package pt.ua.cantinago.orders.api;

import java.time.Instant;
import java.util.List;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderLine;
import pt.ua.cantinago.orders.domain.OrderStatus;

/** What the point of sale sees of an order (US4.1): no delivery code, no pickup token. */
public record QueueOrderDto(Long id, OrderStatus status, List<OrderLine> lines, String location, Instant deliverAt,
        Instant createdAt, Instant readyAt, Long courierId) {

    static QueueOrderDto from(Order o) {
        return new QueueOrderDto(o.getId(), o.getStatus(), o.getLines(), o.getLocation().describe(), o.getDeliverAt(),
                o.getCreatedAt(), o.getReadyAt(), o.getCourierId());
    }
}
