package pt.ua.cantinago.rentals.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    /** BR7: at most one, enforced by a partial unique index. */
    Optional<Reservation> findByCourierIdAndStatus(long courierId, ReservationStatus status);

    List<Reservation> findByStatusAndExpiresAtLessThanEqual(ReservationStatus status, Instant now);
}
