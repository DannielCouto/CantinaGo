package pt.ua.cantinago.orders;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.orders.domain.IncidentKind;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.payments.PaymentService;

/** Couriers report incidents; the assistance closes orders that cannot be delivered normally (SCRUM-62). */
@Service
public class AssistanceService {

    private final OrderRepository orders;
    private final PaymentService payments;
    private final Clock clock;

    public AssistanceService(OrderRepository orders, PaymentService payments, Clock clock) {
        this.orders = orders;
        this.payments = payments;
        this.clock = clock;
    }

    @Transactional
    public Order report(long courierId, long orderId, IncidentKind kind, String description) {
        Order o = locked(orderId);
        o.reportIncident(courierId, kind, description, clock.instant());
        return o;
    }

    /** Orders in couriers' hands: those with an incident first, oldest report first; then by delivery time. */
    @Transactional(readOnly = true)
    public List<Order> inProgress() {
        Comparator<Order> byReport = Comparator.comparing(
                o -> o.getIncident() == null ? Instant.MAX : o.getIncident().reportedAt());
        return orders.findByStatusInOrderByDeliverAtAscCreatedAtAsc(List.of(OrderStatus.ASSIGNED, OrderStatus.PICKED_UP))
                .stream()
                .sorted(byReport)
                .toList();
    }

    /** Delivered without the customer's code; the courier earns as usual (BR14). */
    @Transactional
    public Order confirm(long operatorId, long orderId, String reason) {
        Order o = locked(orderId);
        o.confirmByAssistance(operatorId, reason, clock.instant());
        return o;
    }

    /** The customer is refunded and the courier no longer has the order. */
    @Transactional
    public Order cancel(long operatorId, long orderId, String reason) {
        Order o = locked(orderId);
        o.cancelByAssistance(operatorId, reason, clock.instant());
        payments.refundOrder(o.getId());
        return o;
    }

    /** The courier may be delivering the order at the same moment. */
    private Order locked(long orderId) {
        return orders.findByIdForUpdate(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
    }
}
