package pt.ua.cantinago.orders.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProposalRepository extends JpaRepository<Proposal, Long> {

    List<Proposal> findByStatus(ProposalStatus status);

    Optional<Proposal> findFirstByOrderIdAndCourierIdAndStatus(long orderId, long courierId, ProposalStatus status);

    Optional<Proposal> findFirstByCourierIdAndStatus(long courierId, ProposalStatus status);

    boolean existsByOrderIdAndCourierIdAndStatus(long orderId, long courierId, ProposalStatus status);
}
