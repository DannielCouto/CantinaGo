package pt.ua.cantinago.fleet.domain;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface StationRepository extends JpaRepository<Station, Long> {

    boolean existsByNameIgnoreCase(String name);

    /** Row lock so two returns cannot both take the last free dock (BR3). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Station s where s.id = :id")
    Optional<Station> findByIdForUpdate(long id);
}
