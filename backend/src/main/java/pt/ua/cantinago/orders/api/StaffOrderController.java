package pt.ua.cantinago.orders.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.orders.OrderService;
import pt.ua.cantinago.orders.domain.Order;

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
        return orders.queue(staffId(jwt), vendorId).stream().map(this::dto).toList();
    }

    @PostMapping("/api/orders/{id}/ready")
    public QueueOrderDto ready(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return dto(orders.markReady(staffId(jwt), id));
    }

    public record PickupRequest(@NotBlank String token) {}

    /** US4.3: the staff reads the courier's QR to hand over the right bag. */
    @PostMapping("/api/orders/{id}/pickup")
    public QueueOrderDto pickUp(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody PickupRequest req) {
        return dto(orders.pickUp(staffId(jwt), id, req.token()));
    }

    private QueueOrderDto dto(Order o) {
        return QueueOrderDto.from(o, orders.soldOutIn(o));
    }

    private static long staffId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
