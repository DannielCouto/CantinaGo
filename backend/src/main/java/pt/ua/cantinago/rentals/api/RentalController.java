package pt.ua.cantinago.rentals.api;

import static pt.ua.cantinago.rentals.api.ReservationController.courierId;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.rentals.RentalService;
import pt.ua.cantinago.rentals.domain.Rental;

/** US7.1: a courier unlocks an e-bike and starts a use. */
@RestController
@RequestMapping("/api/rentals")
@PreAuthorize("hasRole('COURIER')")
public class RentalController {

    private final RentalService rentals;

    public RentalController(RentalService rentals) {
        this.rentals = rentals;
    }

    @PostMapping
    public ResponseEntity<RentalDto> unlock(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EBikeCodeRequest req) {
        Rental rental = rentals.unlock(courierId(jwt), req.ebikeCode());
        return ResponseEntity.created(URI.create("/api/rentals/" + rental.getId())).body(RentalDto.from(rental));
    }

    @GetMapping("/active")
    public ResponseEntity<RentalDto> active(@AuthenticationPrincipal Jwt jwt) {
        return rentals.findActiveRental(courierId(jwt))
                .map(r -> ResponseEntity.ok(RentalDto.from(r)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** The courier's rentals, most recent first. */
    @GetMapping
    public List<RentalDto> history(@AuthenticationPrincipal Jwt jwt) {
        return rentals.history(courierId(jwt)).stream().map(RentalDto::from).toList();
    }
}
