package pt.ua.cantinago.orders.api;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.orders.OrderService;

/** The point of sale's side of orders: the queue (US4.1) and marking ready (US4.2). */
@RestController
@PreAuthorize("hasRole('STAFF')")
public class StaffOrderController {

    private final OrderService orders;

    public StaffOrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/api/vendors/{vendorId}/orders")
    public List<QueueOrderDto> queue(@AuthenticationPrincipal Jwt jwt, @PathVariable long vendorId) {
        return orders.queue(staffId(jwt), vendorId).stream().map(QueueOrderDto::from).toList();
    }

    @PostMapping("/api/orders/{id}/ready")
    public QueueOrderDto ready(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return QueueOrderDto.from(orders.markReady(staffId(jwt), id));
    }

    private static long staffId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
