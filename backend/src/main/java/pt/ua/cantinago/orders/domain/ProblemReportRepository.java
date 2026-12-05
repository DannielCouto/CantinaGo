package pt.ua.cantinago.orders.domain;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProblemReportRepository extends JpaRepository<ProblemReport, Long> {

    boolean existsByOrderId(long orderId);

    List<ProblemReport> findByOrderIdIn(Collection<Long> orderIds);

    List<ProblemReport> findByStatusOrderByReportedAt(ProblemStatus status);

    /** Two operators deciding the same report: only one refunds. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ProblemReport r where r.id = :id")
    Optional<ProblemReport> findByIdForUpdate(long id);
}
