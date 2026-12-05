package pt.ua.cantinago.orders.domain;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CourierAvailabilityRepository extends JpaRepository<CourierAvailability, Long> {

    /** Serialises offering and switching for one courier (SCRUM-44). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from CourierAvailability a where a.courierId = :courierId")
    Optional<CourierAvailability> findByIdForUpdate(long courierId);
}
