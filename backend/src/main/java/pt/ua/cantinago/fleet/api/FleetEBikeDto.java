package pt.ua.cantinago.fleet.api;

import java.time.Instant;
import pt.ua.cantinago.fleet.domain.EBike;
import pt.ua.cantinago.fleet.domain.EBikeStatus;
import pt.ua.cantinago.fleet.domain.EBikeType;

/** US7.3: everything the operator and the manager see about a bike. */
public record FleetEBikeDto(String code, EBikeType type, EBikeStatus status, int battery, Double latitude,
        Double longitude, boolean locked, Long stationId, String stationName, Instant lastTelemetryAt,
        boolean maintenancePending) {

    static FleetEBikeDto from(EBike b) {
        return new FleetEBikeDto(b.getCode(), b.getType(), b.getStatus(), b.getBattery(), b.getLatitude(),
                b.getLongitude(), b.isLocked(), b.getStation() == null ? null : b.getStation().getId(),
                b.getStation() == null ? null : b.getStation().getName(), b.getLastTelemetryAt(),
                b.isMaintenancePending());
    }
}
