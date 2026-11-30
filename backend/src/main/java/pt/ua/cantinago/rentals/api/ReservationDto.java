package pt.ua.cantinago.rentals.api;

import java.time.Instant;
import pt.ua.cantinago.rentals.domain.Reservation;
import pt.ua.cantinago.rentals.domain.ReservationStatus;

public record ReservationDto(Long id, String ebikeCode, Instant createdAt, Instant expiresAt,
        ReservationStatus status) {

    static ReservationDto from(Reservation r) {
        return new ReservationDto(r.getId(), r.getEbikeCode(), r.getCreatedAt(), r.getExpiresAt(), r.getStatus());
    }
}
