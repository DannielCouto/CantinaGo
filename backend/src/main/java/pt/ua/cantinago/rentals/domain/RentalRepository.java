package pt.ua.cantinago.rentals.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RentalRepository extends JpaRepository<Rental, Long> {

    Optional<Rental> findByCourierIdAndStatus(long courierId, RentalStatus status);

    /** BR7: at most one, enforced by a partial unique index. */
    default Optional<Rental> findActiveByCourierId(long courierId) {
        return findByCourierIdAndStatus(courierId, RentalStatus.ACTIVE);
    }

    List<Rental> findByCourierIdOrderByStartedAtDesc(long courierId);
}
