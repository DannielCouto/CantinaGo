package pt.ua.cantinago.orders.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface FreeTimeRepository extends JpaRepository<FreeTime, Long> {

    List<FreeTime> findByCourierIdOrderByDayOfWeekAscStartsAtAsc(long courierId);

    @Modifying
    @Query("delete from FreeTime f where f.courierId = :courierId")
    void deleteByCourierId(long courierId);
}
