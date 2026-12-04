package pt.ua.cantinago.orders.api;

import java.time.Instant;
import java.util.List;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderLine;
import pt.ua.cantinago.orders.domain.OrderStatus;

/**
 * What the point of sale sees of an order (US4.1): no delivery code, no pickup token.
 * {@code soldOut} names its dishes that sold out before being prepared (US2.2).
 */
public record QueueOrderDto(Long id, OrderStatus status, List<OrderLine> lines, String location, Instant deliverAt,
        Instant createdAt, Instant readyAt, Long courierId, List<String> soldOut) {

    static QueueOrderDto from(Order o, List<String> soldOut) {
        return new QueueOrderDto(o.getId(), o.getStatus(), o.getLines(), o.getLocation().describe(), o.getDeliverAt(),
                o.getCreatedAt(), o.getReadyAt(), o.getCourierId(), soldOut);
    }
}
