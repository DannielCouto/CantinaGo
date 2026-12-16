package pt.ua.cantinago.accounts.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.CourierApplicationService;
import pt.ua.cantinago.accounts.domain.CourierApplication;
import pt.ua.cantinago.accounts.domain.CourierApplicationStatus;

/** US1.2: any signed-in user applies to be a courier; US1.3: the service manager decides. */
@Tag(name = "Candidaturas a estafeta",
        description = "Um utilizador candidata-se a estafeta e a gestora do serviço decide (US1.2, US1.3)")
@RestController
@RequestMapping("/api/courier-applications")
public class CourierApplicationController {

    private final CourierApplicationService applications;
    private final AccountService accounts;

    public CourierApplicationController(CourierApplicationService applications, AccountService accounts) {
        this.applications = applications;
        this.accounts = accounts;
    }

    public record ApplyRequest(@NotNull String studentNumber) {}

    public record ApproveRequest(boolean safetyTrainingDone) {}

    public record RejectRequest(@NotBlank @Size(max = 300) String reason) {}

    @Operation(summary = "Candidatar-me a estafeta (US1.2)")
    @ApiResponse(responseCode = "201", description = "Candidatura submetida")
    @ApiResponse(responseCode = "400", description = "Pedido inválido ou número de estudante inválido")
    @ApiResponse(responseCode = "409", description = "Já tem uma candidatura pendente ou já é estafeta")
    @PostMapping
    public ResponseEntity<CourierApplicationDto> apply(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ApplyRequest req) {
        CourierApplication application = applications.apply(userId(jwt), req.studentNumber());
        return ResponseEntity.created(URI.create("/api/courier-applications/" + application.getId()))
                .body(toDto(application));
    }

    /** The caller's latest application; 204 when they never applied. */
    @Operation(summary = "A minha candidatura",
            description = "A candidatura mais recente do utilizador.")
    @ApiResponse(responseCode = "200", description = "A candidatura mais recente")
    @ApiResponse(responseCode = "204", description = "O utilizador nunca se candidatou")
    @GetMapping("/mine")
    public ResponseEntity<CourierApplicationDto> mine(@AuthenticationPrincipal Jwt jwt) {
        return applications.mine(userId(jwt)).map(a -> ResponseEntity.ok(toDto(a)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Only pending applications are listed: the ones waiting for a decision. */
    @Operation(summary = "Listar candidaturas pendentes (US1.3)",
            description = "Só se listam as candidaturas à espera de decisão: status tem de ser PENDING.")
    @GetMapping
    @PreAuthorize("hasRole('MANAGER')")
    public List<CourierApplicationDto> list(@RequestParam CourierApplicationStatus status) {
        if (status != CourierApplicationStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only PENDING applications can be listed");
        }
        return applications.pending().stream().map(this::toDto).toList();
    }

    @Operation(summary = "Aprovar candidatura (US1.3)",
            description = "Dá o papel de estafeta. A formação de segurança tem de estar feita se as regras de "
                + "utilização o exigirem.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "A candidatura já foi decidida")
    @ApiResponse(responseCode = "422", description = "Falta a formação de segurança")
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('MANAGER')")
    public CourierApplicationDto approve(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @RequestBody ApproveRequest req) {
        return toDto(applications.approve(id, userId(jwt), req.safetyTrainingDone()));
    }

    @Operation(summary = "Rejeitar candidatura (US1.3)",
            description = "O motivo é mostrado ao candidato.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "A candidatura já foi decidida")
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('MANAGER')")
    public CourierApplicationDto reject(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody RejectRequest req) {
        return toDto(applications.reject(id, userId(jwt), req.reason().strip()));
    }

    private CourierApplicationDto toDto(CourierApplication a) {
        return CourierApplicationDto.from(a, accounts.findById(a.getUserId()).orElse(null));
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
