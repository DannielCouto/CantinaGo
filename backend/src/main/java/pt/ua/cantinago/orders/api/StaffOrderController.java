package pt.ua.cantinago.orders.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.orders.OrderService;
import pt.ua.cantinago.orders.domain.TopDishes;
import pt.ua.cantinago.orders.domain.Order;

/** The point of sale's side of orders: the queue (US4.1) and marking ready (US4.2). */
@Tag(name = "Ponto de venda",
        description = "Fila de pedidos, pratos mais pedidos, pedido pronto e entrega ao estafeta "
                + "(US4.1 a US4.3, US11.2)")
@RestController
@PreAuthorize("hasRole('STAFF')")
public class StaffOrderController {

    private final OrderService orders;

    public StaffOrderController(OrderService orders) {
        this.orders = orders;
    }

    @Operation(summary = "Fila de pedidos (US4.1)",
            description = "Os pedidos pagos do ponto de venda, por hora de entrega.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "403", description = "Papel sem acesso, ou não trabalha neste ponto de venda")
    @GetMapping("/api/vendors/{vendorId}/orders")
    public List<QueueOrderDto> queue(@AuthenticationPrincipal Jwt jwt, @PathVariable long vendorId) {
        return orders.queue(staffId(jwt), vendorId).stream().map(this::dto).toList();
    }

    /** SCRUM-64 (US11.2): the most ordered dishes, for deliveries in the last 1 to 90 days. */
    @Operation(summary = "Pratos mais pedidos (US11.2)",
            description = "Nas entregas dos últimos days dias (1 a 90, 7 por omissão).")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "403", description = "Papel sem acesso, ou não trabalha neste ponto de venda")
    @GetMapping("/api/vendors/{vendorId}/top-dishes")
    public List<TopDishes.DishCount> topDishes(@AuthenticationPrincipal Jwt jwt, @PathVariable long vendorId,
            @RequestParam(defaultValue = "7") @Min(1) @Max(90) int days) {
        return orders.topDishes(staffId(jwt), vendorId, days);
    }

    @Operation(summary = "Marcar pedido como pronto (US4.2)",
            description = "Fica disponível para os estafetas.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "O pedido não está em preparação")
    @PostMapping("/api/orders/{id}/ready")
    public QueueOrderDto ready(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return dto(orders.markReady(staffId(jwt), id));
    }

    public record PickupRequest(@NotBlank String token) {}

    /** US4.3: the staff reads the courier's QR to hand over the right bag. */
    @Operation(summary = "Entregar o saco ao estafeta (US4.3)",
            description = "O funcionário lê o QR do estafeta para confirmar que entrega o saco certo.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "O pedido não está pronto, ou o QR não é deste pedido")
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
