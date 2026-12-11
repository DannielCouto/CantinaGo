package pt.ua.cantinago.fleet.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** SCRUM-1130: the record of e-bikes moved between stations. */
public interface EBikeMoveRepository extends JpaRepository<EBikeMove, Long> {

    List<EBikeMove> findTop20ByOrderByMovedAtDescIdDesc();
}
