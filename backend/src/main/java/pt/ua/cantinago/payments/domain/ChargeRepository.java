package pt.ua.cantinago.payments.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChargeRepository extends JpaRepository<Charge, Long> {

    Optional<Charge> findByRentalIdAndType(Long rentalId, ChargeType type);

    Optional<Charge> findByOrderIdAndType(Long orderId, ChargeType type);

    List<Charge> findByRentalIdOrderById(Long rentalId);

    List<Charge> findByRentalIdInOrderById(List<Long> rentalIds);
}
