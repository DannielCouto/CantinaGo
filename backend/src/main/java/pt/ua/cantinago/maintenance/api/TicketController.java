package pt.ua.cantinago.maintenance.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Clock;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.maintenance.MaintenanceService;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.Ticket;
import pt.ua.cantinago.maintenance.domain.TicketSource;

/** Maintenance tickets: the operator opens and assigns (US7.10), the technician closes (US7.11). */
@Tag(name = "Manutenção",
        description = "Pedidos de manutenção: o operador abre e atribui, o técnico fecha (US7.3, US7.10, US7.11)")
@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final MaintenanceService maintenance;
    private final Clock clock;

    public TicketController(MaintenanceService maintenance, Clock clock) {
        this.maintenance = maintenance;
        this.clock = clock;
    }

    public record OpenRequest(@NotBlank String ebikeCode, @NotNull Severity severity, @NotBlank String description) {}

    public record AssignRequest(@NotNull Long technicianId) {}

    public record CloseRequest(@NotBlank String intervention) {}

    /** Only what the operator needs to pick someone; no contact data. */
    public record TechnicianDto(Long id, String name) {}

    @Operation(summary = "Abrir pedido de manutenção (US7.10)")
    @ApiResponse(responseCode = "201", description = "Pedido aberto")
    @ApiResponse(responseCode = "404", description = "E-bike não encontrada")
    @ApiResponse(responseCode = "409", description = "A e-bike já tem um pedido aberto")
    @PostMapping
    @PreAuthorize("hasRole('OPERATOR')")
    public ResponseEntity<TicketDto> open(@Valid @RequestBody OpenRequest req) {
        Ticket t = maintenance.open(req.ebikeCode(), req.severity(), req.description(), TicketSource.OPERATOR);
        return ResponseEntity.created(URI.create("/api/tickets/" + t.getId())).body(dto(t));
    }

    /** Open tickets ordered by deadline, overdue ones flagged (US7.3). */
    @Operation(summary = "Pedidos abertos (US7.3)",
            description = "Por prazo; os atrasados vêm assinalados.")
    @GetMapping
    @PreAuthorize("hasAnyRole('OPERATOR', 'MANAGER')")
    public List<TicketDto> open() {
        return maintenance.openTickets().stream().map(this::dto).toList();
    }

    @Operation(summary = "Listar técnicos (US7.10)",
            description = "Só o id e o nome, para escolher a quem atribuir.")
    @GetMapping("/technicians")
    @PreAuthorize("hasRole('OPERATOR')")
    public List<TechnicianDto> technicians() {
        return maintenance.technicians().stream().map(u -> new TechnicianDto(u.getId(), u.getName())).toList();
    }

    @Operation(summary = "Atribuir técnico (US7.10)")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "Pedido inválido, ou o utilizador não é técnico")
    @PutMapping("/{id}/technician")
    @PreAuthorize("hasRole('OPERATOR')")
    public TicketDto assign(@PathVariable long id, @Valid @RequestBody AssignRequest req) {
        return dto(maintenance.assign(id, req.technicianId()));
    }

    @Operation(summary = "Os meus pedidos (US7.11)")
    @GetMapping("/mine")
    @PreAuthorize("hasRole('TECHNICIAN')")
    public List<TicketDto> mine(@AuthenticationPrincipal Jwt jwt) {
        return maintenance.assignedTo(userId(jwt)).stream().map(this::dto).toList();
    }

    @Operation(summary = "Fechar pedido (US7.11)",
            description = "Com a intervenção feita; a e-bike volta ao serviço.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "403",
            description = "Papel sem acesso, ou o pedido está atribuído a outro técnico")
    @ApiResponse(responseCode = "409", description = "O pedido já está fechado")
    @PostMapping("/{id}/close")
    @PreAuthorize("hasRole('TECHNICIAN')")
    public TicketDto close(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody CloseRequest req) {
        return dto(maintenance.close(id, userId(jwt), req.intervention()));
    }

    private TicketDto dto(Ticket t) {
        return TicketDto.from(t, clock.instant());
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
