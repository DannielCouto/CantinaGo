package pt.ua.cantinago.orders.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.orders.AssistanceService;
import pt.ua.cantinago.orders.DirectionsService;
import pt.ua.cantinago.orders.DispatchService;
import pt.ua.cantinago.orders.Earnings;
import pt.ua.cantinago.orders.domain.CourierAvailability;
import pt.ua.cantinago.orders.domain.IncidentKind;
import pt.ua.cantinago.orders.domain.Order;

/**
 * The courier switches availability (US5.1), takes orders (US6.1), delivers them (US3.7) and sees the
 * earnings (US9.1).
 */
@Tag(name = "Entregas",
        description = "O estafeta fica disponível, aceita pedidos, entrega-os e vê os ganhos "
                + "(US3.7, US5.1, US6.1, US9.1)")
@RestController
@PreAuthorize("hasRole('COURIER')")
public class DeliveryController {

    private final DispatchService dispatch;
    private final DirectionsService directions;
    private final AssistanceService assistance;
    private final AccountService accounts;

    public DeliveryController(DispatchService dispatch, AssistanceService assistance, AccountService accounts,
            DirectionsService directions) {
        this.dispatch = dispatch;
        this.directions = directions;
        this.assistance = assistance;
        this.accounts = accounts;
    }

    /** {@code groupsWith}: the accepted order this one goes with in one trip (SCRUM-48), or null. */
    public record OfferDto(long orderId, String vendorName, String location, Instant deliverAt, BigDecimal fee,
            Instant expiresAt, Long groupsWith) {}

    public record WaitingDto(int count) {}

    public record DeliverRequest(@NotBlank String code) {}

    /** {@code changedAt} is null when the courier never switched. */
    public record AvailabilityDto(boolean available, Instant changedAt) {
        static AvailabilityDto from(CourierAvailability a) {
            return new AvailabilityDto(a.isAvailable(), a.getChangedAt());
        }
    }

    public record AvailabilityRequest(@NotNull Boolean available) {}

    public record IncidentRequest(@NotNull IncidentKind kind, @Size(max = 300) String description) {}

    /** SCRUM-44 */
    @Operation(summary = "A minha disponibilidade (US5.1)")
    @GetMapping("/api/couriers/me/availability")
    public AvailabilityDto availability(@AuthenticationPrincipal Jwt jwt) {
        return AvailabilityDto.from(dispatch.availability(courierId(jwt)));
    }

    /** SCRUM-44: switching off withdraws the order currently proposed to the courier. */
    @Operation(summary = "Mudar a minha disponibilidade (US5.1)",
            description = "Ficar indisponível retira o pedido que estiver proposto ao estafeta.")
    @PutMapping("/api/couriers/me/availability")
    public AvailabilityDto setAvailability(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AvailabilityRequest req) {
        return AvailabilityDto.from(dispatch.setAvailable(courierId(jwt), req.available()));
    }

    /** BR17: the offer must be accepted before {@code expiresAt}. */
    @Operation(summary = "Pedir uma proposta de entrega (US6.1)",
            description = "Propõe o próximo pedido pronto. Tem de ser aceite antes de expiresAt (BR17); "
                + "groupsWith indica o pedido aceite com que pode seguir na mesma viagem.")
    @ApiResponse(responseCode = "200", description = "Pedido proposto")
    @ApiResponse(responseCode = "204", description = "Não há pedidos para este estafeta")
    @PostMapping("/api/deliveries/offer")
    public ResponseEntity<OfferDto> offer(@AuthenticationPrincipal Jwt jwt) {
        return dispatch.offer(courierId(jwt)).map(p -> {
            Order o = dispatch.order(p.getOrderId());
            return ResponseEntity.ok(new OfferDto(o.getId(), o.getVendorName(), o.getLocation().describe(),
                    o.getDeliverAt(), o.getDeliveryFee().add(o.getTip()), p.getExpiresAt(),
                    dispatch.groupedWith(courierId(jwt), o).orElse(null)));
        }).orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** US4.2: ready orders the courier can ask for. */
    @Operation(summary = "Pedidos à espera (US4.2)",
            description = "Quantos pedidos prontos o estafeta pode pedir.")
    @GetMapping("/api/deliveries/waiting")
    public WaitingDto waiting(@AuthenticationPrincipal Jwt jwt) {
        return new WaitingDto(dispatch.waiting(courierId(jwt)));
    }

    @Operation(summary = "Aceitar a proposta (US6.1)")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "A proposta expirou ou não é deste estafeta")
    @PostMapping("/api/deliveries/{orderId}/accept")
    public CourierOrderDto accept(@AuthenticationPrincipal Jwt jwt, @PathVariable long orderId) {
        return toDto(dispatch.accept(courierId(jwt), orderId));
    }

    @Operation(summary = "Recusar a proposta (US6.1)")
    @ApiResponse(responseCode = "204", description = "Proposta recusada")
    @PostMapping("/api/deliveries/{orderId}/refuse")
    public ResponseEntity<Void> refuse(@AuthenticationPrincipal Jwt jwt, @PathVariable long orderId) {
        dispatch.refuse(courierId(jwt), orderId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Entregas em curso",
            description = "Os pedidos aceites, com as indicações até ao edifício (US8.2).")
    @GetMapping("/api/deliveries")
    public List<CourierOrderDto> carrying(@AuthenticationPrincipal Jwt jwt) {
        return dispatch.carrying(courierId(jwt)).stream().map(this::toDto).toList();
    }

    @Operation(summary = "Confirmar entrega (US3.7)",
            description = "Com o código que o cliente mostra.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "O pedido ainda não foi levantado")
    @ApiResponse(responseCode = "422", description = "O código de entrega está errado")
    @PostMapping("/api/deliveries/{orderId}/deliver")
    public CourierOrderDto deliver(@AuthenticationPrincipal Jwt jwt, @PathVariable long orderId,
            @Valid @RequestBody DeliverRequest req) {
        return toDto(dispatch.deliver(courierId(jwt), orderId, req.code()));
    }

    /** SCRUM-62: the customer is absent, there was an accident... */
    @Operation(summary = "Reportar incidente (SCRUM-62)",
            description = "Cliente ausente, acidente...: o pedido passa para a assistência.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "O pedido não está a ser entregue por este estafeta")
    @PostMapping("/api/deliveries/{orderId}/incident")
    public CourierOrderDto reportIncident(@AuthenticationPrincipal Jwt jwt, @PathVariable long orderId,
            @Valid @RequestBody IncidentRequest req) {
        return toDto(assistance.report(courierId(jwt), orderId, req.kind(), req.description()));
    }

    @Operation(summary = "Os meus ganhos (US9.1)",
            description = "Taxas de entrega e gorjetas.")
    @GetMapping("/api/earnings")
    public Earnings earnings(@AuthenticationPrincipal Jwt jwt) {
        return dispatch.earnings(courierId(jwt));
    }

    private CourierOrderDto toDto(Order o) {
        String customer = accounts.findById(o.getCustomerId()).map(UserAccount::getName).orElse("");
        return CourierOrderDto.from(o, customer, directions.to(o));
    }

    private static long courierId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
