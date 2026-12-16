package pt.ua.cantinago.orders.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.orders.ArrivalService;
import pt.ua.cantinago.orders.OrderService;
import pt.ua.cantinago.orders.OrderService.LineRequest;
import pt.ua.cantinago.orders.OrderService.LocationRequest;
import pt.ua.cantinago.orders.PaymentMethod;
import pt.ua.cantinago.orders.ProblemService;
import pt.ua.cantinago.orders.domain.Building;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.ProblemReport;

/** The customer orders, pays and follows a meal (US3.1, US3.2, US3.3, US3.5); US8.1 buildings. */
@Tag(name = "Encomendas",
        description = "O cliente encomenda, paga, acompanha, cancela, avalia e dá gorjeta "
                + "(US3.1 a US3.5, SCRUM-58, SCRUM-60)")
@RestController
public class OrderController {

    private final OrderService orders;
    private final ProblemService problems;
    private final ArrivalService arrival;

    public OrderController(OrderService orders, ProblemService problems, ArrivalService arrival) {
        this.orders = orders;
        this.arrival = arrival;
        this.problems = problems;
    }

    public record Line(@NotNull Long productId, @Min(1) int quantity) {}

    public record PlaceRequest(@NotNull Long vendorId, @NotEmpty List<@Valid Line> lines,
            @NotNull LocationRequest location, @NotNull Instant deliverAt) {}

    public record PayRequest(@NotNull PaymentMethod method) {}

    public record RatingRequest(int stars, @Size(max = 300) String comment) {}

    public record TipRequest(@NotNull BigDecimal amount) {}

    public record BuildingDto(Long id, String name, double latitude, double longitude, List<String> rooms) {

        static BuildingDto from(Building b) {
            return new BuildingDto(b.getId(), b.getName(), b.getLatitude(), b.getLongitude(), b.getRooms());
        }
    }

    @Operation(summary = "Fazer encomenda (US3.1)",
            description = "Encomenda num ponto de venda, para um edifício do campus ou uma morada dentro da zona "
                + "de serviço, a entregar à hora indicada.")
    @ApiResponse(responseCode = "201", description = "Encomenda criada, por pagar")
    @ApiResponse(responseCode = "404", description = "Ponto de venda ou produto não encontrado")
    @ApiResponse(responseCode = "422",
            description = "Recusada: fora do horário ou da zona, antecedência insuficiente ou prato esgotado")
    @PostMapping("/api/orders")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<OrderDto> place(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PlaceRequest req) {
        List<LineRequest> lines = req.lines().stream().map(l -> new LineRequest(l.productId(), l.quantity())).toList();
        Order o = orders.place(userId(jwt), req.vendorId(), lines, req.location(), req.deliverAt());
        return ResponseEntity.created(URI.create("/api/orders/" + o.getId())).body(OrderDto.from(o));
    }

    @Operation(summary = "Pagar encomenda (US3.2)",
            description = "Pagamento simulado; não move dinheiro.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "402", description = "Pagamento recusado")
    @ApiResponse(responseCode = "409", description = "A encomenda já foi paga ou cancelada")
    @PostMapping("/api/orders/{id}/payment")
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderDto pay(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody PayRequest req) {
        return OrderDto.from(orders.pay(userId(jwt), id, req.method()));
    }

    /** US3.4: cancel before preparation; a paid order is refunded. */
    @Operation(summary = "Cancelar encomenda (US3.4)",
            description = "Só antes de a preparação começar; uma encomenda paga é reembolsada.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "A encomenda já não pode ser cancelada")
    @PostMapping("/api/orders/{id}/cancel")
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return OrderDto.from(orders.cancel(userId(jwt), id));
    }

    /** SCRUM-60: 1 to 5 stars, once, on a delivered order. */
    @Operation(summary = "Avaliar a entrega (SCRUM-60)",
            description = "De 1 a 5 estrelas, uma vez, numa encomenda entregue.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "A encomenda não foi entregue ou já foi avaliada")
    @PostMapping("/api/orders/{id}/rating")
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderDto rate(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody RatingRequest req) {
        Order o = orders.rate(userId(jwt), id, req.stars(), req.comment());
        return OrderDto.from(o, problems.ofOrders(List.of(o.getId())).get(o.getId()));
    }

    /** SCRUM-58: tip the courier once, from 0.50 to 10.00 EUR, on a delivered order. */
    @Operation(summary = "Dar gorjeta ao estafeta (SCRUM-58)",
            description = "Uma vez, de 0,50 a 10,00 EUR, numa encomenda entregue.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "402", description = "Pagamento recusado")
    @ApiResponse(responseCode = "409", description = "A encomenda não foi entregue ou já tem gorjeta")
    @PostMapping("/api/orders/{id}/tip")
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderDto tip(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody TipRequest req) {
        Order o = orders.tip(userId(jwt), id, req.amount());
        return OrderDto.from(o, problems.ofOrders(List.of(o.getId())).get(o.getId()));
    }

    @Operation(summary = "Ver uma encomenda (US3.3)",
            description = "O estado, o código de entrega e se o estafeta está a chegar.")
    @GetMapping("/api/orders/{id}")
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderDto one(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        Order o = orders.mine(userId(jwt), id);
        return OrderDto.from(o, problems.ofOrders(List.of(o.getId())).get(o.getId()), arrival.isArriving(o));
    }

    @Operation(summary = "As minhas encomendas (US3.3)")
    @GetMapping("/api/orders")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<OrderDto> mine(@AuthenticationPrincipal Jwt jwt) {
        List<Order> mine = orders.myOrders(userId(jwt));
        Map<Long, ProblemReport> reported = problems.ofOrders(mine.stream().map(Order::getId).toList());
        return mine.stream().map(o -> OrderDto.from(o, reported.get(o.getId()), arrival.isArriving(o))).toList();
    }

    @Operation(summary = "Listar edifícios (US8.1)",
            description = "Os edifícios do campus onde se pode entregar, com as salas.")
    @GetMapping("/api/buildings")
    public List<BuildingDto> buildings() {
        return orders.buildings().stream().map(BuildingDto::from).toList();
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
