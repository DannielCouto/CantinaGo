package pt.ua.cantinago.fleet.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.fleet.domain.Station;

@Tag(name = "Estações", description = "Estações da frota e e-bikes reserváveis (US7.1, US7.7, US7.14)")
@RestController
@RequestMapping("/api/stations")
public class StationController {

    private final FleetService fleet;

    public StationController(FleetService fleet) {
        this.fleet = fleet;
    }

    @Operation(summary = "Listar estações", description = "Todas as estações, com a ocupação atual.")
    @SecurityRequirements
    @GetMapping
    public List<StationDto> list() {
        return fleet.listStations().stream().map(StationDto::from).toList();
    }

    public record CapacityRequest(@Min(0) int capacity) {}

    public record RegisterStationRequest(@NotBlank String name, @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude, @Min(0) int capacity) {}

    /** US7.7: the operator registers a station. */
    @Operation(summary = "Registar estação (US7.7)")
    @ApiResponse(responseCode = "201", description = "Estação registada")
    @PostMapping
    @PreAuthorize("hasRole('OPERATOR')")
    public ResponseEntity<StationDto> register(@Valid @RequestBody RegisterStationRequest req) {
        Station s = fleet.registerStation(req.name(), req.latitude(), req.longitude(), req.capacity());
        return ResponseEntity.created(URI.create("/api/stations/" + s.getId())).body(StationDto.from(s));
    }

    /** US7.14: the service manager sets the capacity of a station. */
    @Operation(summary = "Alterar a capacidade de uma estação (US7.14)")
    @PutMapping("/{id}/capacity")
    @PreAuthorize("hasRole('MANAGER')")
    public StationDto changeCapacity(@PathVariable long id, @Valid @RequestBody CapacityRequest req) {
        return StationDto.from(fleet.changeCapacity(id, req.capacity()));
    }

    @Operation(summary = "E-bikes reserváveis numa estação",
            description = "As e-bikes que um estafeta pode reservar agora nesta estação, opcionalmente só de um "
                    + "tipo (US7.1).")
    @SecurityRequirements
    @GetMapping("/{id}/ebikes")
    public List<EBikeDto> reservableEBikes(@PathVariable long id, @RequestParam(required = false) EBikeType type) {
        if (fleet.findStation(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Station " + id + " not found");
        }
        return fleet.reservableEBikes(id, type).stream().map(EBikeDto::from).toList();
    }
}
