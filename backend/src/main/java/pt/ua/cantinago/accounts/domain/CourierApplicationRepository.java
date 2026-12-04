package pt.ua.cantinago.accounts.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourierApplicationRepository extends JpaRepository<CourierApplication, Long> {

    Optional<CourierApplication> findFirstByUserIdOrderByAppliedAtDesc(long userId);

    boolean existsByUserIdAndStatus(long userId, CourierApplicationStatus status);

    List<CourierApplication> findByStatusOrderByAppliedAt(CourierApplicationStatus status);
}
