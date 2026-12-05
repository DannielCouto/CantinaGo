package pt.ua.cantinago.orders;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.OptionalDouble;
import org.springframework.stereotype.Component;
import pt.ua.cantinago.backoffice.DeliveryStats;
import pt.ua.cantinago.backoffice.DeliveryStatsSource;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;

/**
 * US11.1: deliveries, delivery time and cancellations for the service manager's indicators. The
 * delivery time runs from the food being ready to the delivery: orders are scheduled, so counting
 * from their creation would add hours of waiting. An order is counted as cancelled in the period it
 * was created in, as cancellations are not timestamped.
 */
@Component
public class OrderDeliveryStats implements DeliveryStatsSource {

    private final OrderRepository orders;

    public OrderDeliveryStats(OrderRepository orders) {
        this.orders = orders;
    }

    @Override
    public DeliveryStats deliveryStats(Instant from, Instant to) {
        List<Order> delivered = orders.findByDeliveredAtGreaterThanEqualAndDeliveredAtLessThan(from, to);
        OptionalDouble average = delivered.stream()
                .filter(o -> o.getReadyAt() != null)
                .mapToDouble(o -> Duration.between(o.getReadyAt(), o.getDeliveredAt()).toSeconds() / 60.0)
                .average();
        return new DeliveryStats(delivered.size(), average.isPresent() ? average.getAsDouble() : null,
                orders.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to),
                orders.countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(OrderStatus.CANCELLED, from, to));
    }
}
