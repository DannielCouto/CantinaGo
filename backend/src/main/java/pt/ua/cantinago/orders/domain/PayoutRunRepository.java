package pt.ua.cantinago.orders.domain;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayoutRunRepository extends JpaRepository<PayoutRun, Long> {

    boolean existsByKindAndPeriodStart(PayoutPeriod.Kind kind, LocalDate periodStart);

    @EntityGraph(attributePaths = "payouts")
    List<PayoutRun> findAllByOrderByPeriodStartDescIdDesc();
}
