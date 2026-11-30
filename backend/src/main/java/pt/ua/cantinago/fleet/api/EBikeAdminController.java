package pt.ua.cantinago.fleet.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.domain.EBike;
import pt.ua.cantinago.fleet.domain.EBikeType;

/** The operator registers e-bikes and manages their lifecycle (US7.7, US7.8); US7.3 fleet view. */
@RestController
@RequestMapping("/api/ebikes")
public class EBikeAdminController {

    private final FleetService fleet;

    public EBikeAdminController(FleetService fleet) {
        this.fleet = fleet;
    }

    public record RegisterRequest(@NotBlank @Pattern(regexp = "[A-Z]{2}-\\d{2,4}") String code,
            @NotNull EBikeType type, @NotNull Long stationId) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('OPERATOR', 'MANAGER')")
    public List<FleetEBikeDto> all() {
        return fleet.allEBikes().stream().map(FleetEBikeDto::from).toList();
    }

    @PostMapping
    @PreAuthorize("hasRole('OPERATOR')")
    public ResponseEntity<FleetEBikeDto> register(@Valid @RequestBody RegisterRequest req) {
        EBike bike = fleet.registerEBike(req.code(), req.type(), req.stationId());
        return ResponseEntity.created(URI.create("/api/ebikes/" + bike.getCode())).body(FleetEBikeDto.from(bike));
    }

    @PostMapping("/{code}/deactivate")
    @PreAuthorize("hasRole('OPERATOR')")
    public FleetEBikeDto deactivate(@PathVariable String code) {
        return FleetEBikeDto.from(fleet.deactivate(code));
    }

    @PostMapping("/{code}/activate")
    @PreAuthorize("hasRole('OPERATOR')")
    public FleetEBikeDto activate(@PathVariable String code) {
        return FleetEBikeDto.from(fleet.activate(code));
    }

    @PostMapping("/{code}/retire")
    @PreAuthorize("hasRole('OPERATOR')")
    public FleetEBikeDto retire(@PathVariable String code) {
        return FleetEBikeDto.from(fleet.retire(code));
    }
}
