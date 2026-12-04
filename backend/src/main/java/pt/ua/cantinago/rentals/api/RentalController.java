package pt.ua.cantinago.rentals.api;

import static pt.ua.cantinago.rentals.api.ReservationController.courierId;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.payments.PaymentService;
import pt.ua.cantinago.payments.domain.Charge;
import pt.ua.cantinago.rentals.RentalService;
import pt.ua.cantinago.rentals.domain.Rental;

/** US7.1, US7.5, US9.4: a courier unlocks an e-bike, returns it and sees past rentals. */
@RestController
@RequestMapping("/api/rentals")
@PreAuthorize("hasRole('COURIER')")
public class RentalController {

    private final RentalService rentals;
    private final PaymentService payments;

    public RentalController(RentalService rentals, PaymentService payments) {
        this.rentals = rentals;
        this.payments = payments;
    }

    public record ReturnRequest(@NotNull Long endStationId) {}

    /** {@code stationId} is where the bike was left; not needed in the first 5 minutes. */
    public record FaultRequest(@NotBlank String description, Long stationId) {}

    @PostMapping
    public ResponseEntity<RentalDto> unlock(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EBikeCodeRequest req) {
        Rental rental = rentals.unlock(courierId(jwt), req.ebikeCode());
        return ResponseEntity.created(URI.create("/api/rentals/" + rental.getId())).body(withCharges(rental));
    }

    /** Ends the use at a station (sequence diagram 5): 409 when the station is full (BR3). */
    @PatchMapping("/{id}")
    public RentalDto returnBike(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody ReturnRequest req) {
        return withCharges(rentals.returnBike(courierId(jwt), id, req.endStationId()));
    }

    /** US7.2: report a fault during the use and free the courier to take another bike. */
    @PostMapping("/{id}/fault")
    public RentalDto reportFault(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody FaultRequest req) {
        return withCharges(rentals.reportFault(courierId(jwt), id, req.description(), req.stationId()));
    }

    @GetMapping("/active")
    public ResponseEntity<RentalDto> active(@AuthenticationPrincipal Jwt jwt) {
        return rentals.findActiveRental(courierId(jwt))
                .map(r -> ResponseEntity.ok(withCharges(r)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** US9.4: the courier's rentals, most recent first, with deposits and overtime. */
    @GetMapping
    public List<RentalDto> history(@AuthenticationPrincipal Jwt jwt) {
        List<Rental> list = rentals.history(courierId(jwt));
        Map<Long, List<Charge>> byRental = payments.forRentals(list.stream().map(Rental::getId).toList())
                .stream().collect(Collectors.groupingBy(Charge::getRentalId));
        return list.stream().map(r -> RentalDto.from(r, byRental.getOrDefault(r.getId(), List.of()))).toList();
    }

    private RentalDto withCharges(Rental rental) {
        return RentalDto.from(rental, rental.getId() == null ? List.of() : payments.forRental(rental.getId()));
    }
}
