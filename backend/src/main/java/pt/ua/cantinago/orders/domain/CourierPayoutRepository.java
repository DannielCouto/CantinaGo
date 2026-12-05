package pt.ua.cantinago.orders.domain;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourierPayoutRepository extends JpaRepository<CourierPayout, Long> {

    @EntityGraph(attributePaths = "run")
    List<CourierPayout> findByCourierIdOrderByRunPeriodStartDescIdDesc(long courierId);
}
