package pt.ua.cantinago.rentals.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.rentals.RentalService;
import pt.ua.cantinago.rentals.domain.Reservation;

/** US7.1: a courier reserves an e-bike before picking it up. */
@Tag(name = "Reservas", description = "O estafeta reserva uma e-bike antes de a ir buscar (US7.1)")
@RestController
@RequestMapping("/api/reservations")
@PreAuthorize("hasRole('COURIER')")
public class ReservationController {

    private final RentalService rentals;

    public ReservationController(RentalService rentals) {
        this.rentals = rentals;
    }

    @Operation(summary = "Reservar e-bike (US7.1)")
    @ApiResponse(responseCode = "201", description = "E-bike reservada")
    @ApiResponse(responseCode = "404", description = "E-bike não encontrada")
    @ApiResponse(responseCode = "409",
            description = "O estafeta já tem uma reserva ou aluguer, ou a e-bike não está disponível")
    @PostMapping
    public ResponseEntity<ReservationDto> reserve(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody EBikeCodeRequest req) {
        Reservation r = rentals.reserve(courierId(jwt), req.ebikeCode());
        return ResponseEntity.created(URI.create("/api/reservations/" + r.getId())).body(ReservationDto.from(r));
    }

    @Operation(summary = "A minha reserva ativa")
    @ApiResponse(responseCode = "200", description = "A reserva ativa")
    @ApiResponse(responseCode = "204", description = "O estafeta não tem reserva ativa")
    @GetMapping("/active")
    public ResponseEntity<ReservationDto> active(@AuthenticationPrincipal Jwt jwt) {
        return rentals.findActiveReservation(courierId(jwt))
                .map(r -> ResponseEntity.ok(ReservationDto.from(r)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @Operation(summary = "Cancelar reserva")
    @ApiResponse(responseCode = "204", description = "Reserva cancelada")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        rentals.cancelReservation(courierId(jwt), id);
        return ResponseEntity.noContent().build();
    }

    static long courierId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
