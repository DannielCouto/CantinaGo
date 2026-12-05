package pt.ua.cantinago.fleet.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface EBikeRepository extends JpaRepository<EBike, Long> {

    Optional<EBike> findByCode(String code);

    boolean existsByCode(String code);

    /** The station is fetched too, for the fleet view outside the transaction. */
    @EntityGraph(attributePaths = "station")
    List<EBike> findAllByOrderByCode();

    /** Row lock so two couriers cannot reserve or unlock the same bike at once (4.1, concurrency). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from EBike b where b.code = :code")
    Optional<EBike> findByCodeForUpdate(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from EBike b where b.id = :id")
    Optional<EBike> findByIdForUpdate(long id);

    List<EBike> findByStationIdOrderByCode(Long stationId);

    /** BR3: docks taken at a station (retired bikes no longer take a dock). */
    long countByStationIdAndStatusNot(Long stationId, EBikeStatus status);

    @Query("select b.station.id from EBike b where b.code = :code")
    Long findStationIdByCode(String code);

    /** US11.3: e-bikes not in {@code status}. */
    long countByStatusNot(EBikeStatus status);

    /** US11.3: e-bikes in none of {@code statuses}. */
    long countByStatusNotIn(Collection<EBikeStatus> statuses);
}
