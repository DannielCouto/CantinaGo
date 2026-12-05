package pt.ua.cantinago.rentals.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RentalRepository extends JpaRepository<Rental, Long> {

    Optional<Rental> findByCourierIdAndStatus(long courierId, RentalStatus status);

    /** BR7: at most one, enforced by a partial unique index. */
    default Optional<Rental> findActiveByCourierId(long courierId) {
        return findByCourierIdAndStatus(courierId, RentalStatus.ACTIVE);
    }

    List<Rental> findByCourierIdOrderByStartedAtDesc(long courierId);

    /**
     * US11.3: uses that were running at some point in {@code [from, to)}. Uses cancelled at no cost
     * (US7.2) are left out.
     */
    @Query("select r from Rental r where r.status <> pt.ua.cantinago.rentals.domain.RentalStatus.CANCELLED"
            + " and r.startedAt < :to and (r.endedAt is null or r.endedAt > :from)")
    List<Rental> findOverlapping(Instant from, Instant to);
}
