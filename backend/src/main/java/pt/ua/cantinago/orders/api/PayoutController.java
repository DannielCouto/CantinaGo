package pt.ua.cantinago.orders.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.orders.PayoutService;
import pt.ua.cantinago.orders.domain.CourierPayout;
import pt.ua.cantinago.orders.domain.PayoutPeriod;
import pt.ua.cantinago.orders.domain.PayoutRun;

/** US9.3: the manager generates the courier payouts; each courier sees theirs. No money is moved. */
@Tag(name = "Pagamentos a estafetas",
        description = "A gestora gera os pagamentos por período e cada estafeta vê os seus; não move dinheiro (US9.3)")
@RestController
@RequestMapping("/api/payouts")
public class PayoutController {

    private final PayoutService payouts;
    private final AccountService accounts;

    public PayoutController(PayoutService payouts, AccountService accounts) {
        this.payouts = payouts;
        this.accounts = accounts;
    }

    public record GenerateRequest(@NotNull PayoutPeriod.Kind period, @NotNull LocalDate start) {}

    public record PayoutDto(long courierId, String courierName, int deliveries, BigDecimal fees, BigDecimal tips,
            BigDecimal total) {}

    public record RunDto(long id, PayoutPeriod.Kind period, LocalDate start, LocalDate end, Instant generatedAt,
            String generatedBy, BigDecimal total, List<PayoutDto> payouts) {}

    public record MyPayoutDto(long id, PayoutPeriod.Kind period, LocalDate start, LocalDate end, Instant generatedAt,
            int deliveries, BigDecimal fees, BigDecimal tips, BigDecimal total) {}

    @Operation(summary = "Gerar pagamentos de um período (US9.3)",
            description = "Uma semana ou um mês que já tenha terminado.")
    @ApiResponse(responseCode = "201", description = "Pagamentos gerados")
    @ApiResponse(responseCode = "400", description = "Pedido inválido ou o período ainda não terminou")
    @ApiResponse(responseCode = "409", description = "O período já foi pago")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public RunDto generate(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GenerateRequest req) {
        return dto(payouts.generate(req.period(), req.start(), Long.parseLong(jwt.getSubject())));
    }

    @Operation(summary = "Listar pagamentos gerados (US9.3)")
    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public List<RunDto> runs() {
        return payouts.runs().stream().map(this::dto).toList();
    }

    @Operation(summary = "Os meus pagamentos (US9.3)")
    @GetMapping("/me")
    @PreAuthorize("hasRole('COURIER')")
    public List<MyPayoutDto> mine(@AuthenticationPrincipal Jwt jwt) {
        return payouts.mine(Long.parseLong(jwt.getSubject())).stream().map(p -> {
            PayoutPeriod period = p.getRun().getPeriod();
            return new MyPayoutDto(p.getId(), period.kind(), period.start(), period.end(), p.getRun().getGeneratedAt(),
                    p.getDeliveries(), p.getFees(), p.getTips(), p.getTotal());
        }).toList();
    }

    private RunDto dto(PayoutRun run) {
        PayoutPeriod period = run.getPeriod();
        List<PayoutDto> list = run.getPayouts().stream()
                .map(p -> new PayoutDto(p.getCourierId(), name(p.getCourierId()), p.getDeliveries(), p.getFees(),
                        p.getTips(), p.getTotal()))
                .toList();
        return new RunDto(run.getId(), period.kind(), period.start(), period.end(), run.getGeneratedAt(),
                name(run.getGeneratedBy()), run.total(), list);
    }

    private String name(long userId) {
        return accounts.findById(userId).map(UserAccount::getName).orElse("#" + userId);
    }
}
