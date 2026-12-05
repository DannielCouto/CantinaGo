package pt.ua.cantinago.orders.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface FreeTimeRepository extends JpaRepository<FreeTime, Long> {

    List<FreeTime> findByCourierIdOrderByDayOfWeekAscStartsAtAsc(long courierId);

    /** Serialises saving a courier's week (SCRUM-45). Returns the courier id, or null if there is no such user. */
    @Query(value = "SELECT id FROM users WHERE id = :courierId FOR UPDATE", nativeQuery = true)
    Long lockCourier(long courierId);

    @Modifying
    @Query("delete from FreeTime f where f.courierId = :courierId")
    void deleteByCourierId(long courierId);
}
