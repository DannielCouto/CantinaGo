package pt.ua.cantinago.fleet.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.time.Instant;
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
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.domain.EBike;
import pt.ua.cantinago.fleet.domain.EBikeMove;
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

    /** SCRUM-1130 (US7.13): where an e-bike goes. */
    public record MoveRequest(@NotNull Long toStationId) {}

    /** SCRUM-1130: a recorded move, with the names the stations had at the time. */
    public record MoveDto(String ebikeCode, String from, String to, Instant movedAt) {

        static MoveDto from(EBikeMove m) {
            return new MoveDto(m.getEbikeCode(), m.getFromStationName(), m.getToStationName(), m.getMovedAt());
        }
    }

    /** SCRUM-1130 (US7.13): the operator takes a docked e-bike to another station to balance the offer. */
    @PostMapping("/{code}/moves")
    @PreAuthorize("hasRole('OPERATOR')")
    public ResponseEntity<MoveDto> move(@AuthenticationPrincipal Jwt jwt, @PathVariable String code,
            @Valid @RequestBody MoveRequest req) {
        EBikeMove m = fleet.move(code, req.toStationId(), Long.parseLong(jwt.getSubject()));
        return ResponseEntity.status(HttpStatus.CREATED).body(MoveDto.from(m));
    }

    @GetMapping("/moves")
    @PreAuthorize("hasAnyRole('OPERATOR', 'MANAGER')")
    public List<MoveDto> recentMoves() {
        return fleet.recentMoves().stream().map(MoveDto::from).toList();
    }
}
