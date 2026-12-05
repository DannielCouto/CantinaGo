package pt.ua.cantinago.accounts.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CourierApplicationRepository extends JpaRepository<CourierApplication, Long> {

    /** Locks the row, so two managers deciding the same application at once take turns. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from CourierApplication a where a.id = :id")
    Optional<CourierApplication> findLockedById(long id);

    Optional<CourierApplication> findFirstByUserIdOrderByAppliedAtDesc(long userId);

    boolean existsByUserIdAndStatus(long userId, CourierApplicationStatus status);

    List<CourierApplication> findByStatusOrderByAppliedAt(CourierApplicationStatus status);
}
