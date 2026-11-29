package pt.ua.cantinago.rentals.api;

import java.time.Instant;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.RentalStatus;

public record RentalDto(Long id, String ebikeCode, Long startStationId, Instant startedAt, int maxRentalMinutes,
        Long endStationId, Instant endedAt, RentalStatus status) {

    static RentalDto from(Rental r) {
        return new RentalDto(r.getId(), r.getEbikeCode(), r.getStartStationId(), r.getStartedAt(),
                r.getMaxRentalMinutes(), r.getEndStationId(), r.getEndedAt(), r.getStatus());
    }
}
