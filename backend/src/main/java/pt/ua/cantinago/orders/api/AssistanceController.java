package pt.ua.cantinago.orders.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Optional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.orders.AssistanceService;
import pt.ua.cantinago.orders.domain.Order;

/** The operator helps couriers with orders they cannot deliver (SCRUM-62); the manager reassigns them (SCRUM-50). */
@Tag(name = "Assistência",
        description = "O operador resolve pedidos que o estafeta não conseguiu entregar e a gestora reatribui-os "
                + "(SCRUM-50, SCRUM-62)")
@RestController
@RequestMapping("/api/assistance/orders")
@PreAuthorize("hasRole('OPERATOR')")
public class AssistanceController {

    private final AssistanceService assistance;
    private final AccountService accounts;

    public AssistanceController(AssistanceService assistance, AccountService accounts) {
        this.assistance = assistance;
        this.accounts = accounts;
    }

    public record CloseRequest(@NotBlank @Size(max = 300) String reason) {}

    @Operation(summary = "Pedidos em assistência (SCRUM-62)")
    @GetMapping
    @PreAuthorize("hasAnyRole('OPERATOR', 'MANAGER')")
    public List<AssistedOrderDto> inProgress() {
        return assistance.inProgress().stream().map(this::toDto).toList();
    }

    @Operation(summary = "Dar o pedido como entregue (SCRUM-62)",
            description = "Fecha a assistência com o motivo.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "O pedido não está em assistência")
    @PostMapping("/{id}/confirm")
    public AssistedOrderDto confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody CloseRequest req) {
        return toDto(assistance.confirm(Long.parseLong(jwt.getSubject()), id, req.reason()));
    }

    @Operation(summary = "Cancelar o pedido (SCRUM-62)",
            description = "Fecha a assistência com o motivo; o cliente é reembolsado.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "O pedido não está em assistência")
    @PostMapping("/{id}/cancel")
    public AssistedOrderDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody CloseRequest req) {
        return toDto(assistance.cancel(Long.parseLong(jwt.getSubject()), id, req.reason()));
    }

    /** SCRUM-50: the manager puts an order back in the queue, before pickup, for another courier. */
    @Operation(summary = "Reatribuir pedido (SCRUM-50)",
            description = "Devolve o pedido à fila, antes do levantamento, para outro estafeta.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "O pedido já foi levantado")
    @PostMapping("/{id}/release")
    @PreAuthorize("hasRole('MANAGER')")
    public AssistedOrderDto release(@PathVariable long id) {
        return toDto(assistance.release(id));
    }

    private AssistedOrderDto toDto(Order o) {
        Optional<UserAccount> customer = accounts.findById(o.getCustomerId());
        Optional<UserAccount> courier = Optional.ofNullable(o.getCourierId()).flatMap(accounts::findById);
        return AssistedOrderDto.from(o, customer.map(UserAccount::getName).orElse(""),
                customer.map(UserAccount::getEmail).orElse(""), courier.map(UserAccount::getName).orElse(""));
    }
}
