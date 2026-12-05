package pt.ua.cantinago.orders.domain;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByCustomerIdOrderByCreatedAtDesc(long customerId);

    /** Row lock: two couriers accepting the same order, only one gets it (4.1). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findByIdForUpdate(long id);

    List<Order> findByStatusOrderByDeliverAtAscCreatedAtAsc(OrderStatus status);

    List<Order> findByStatusInOrderByDeliverAtAscCreatedAtAsc(List<OrderStatus> statuses);

    long countByCourierIdAndStatusIn(long courierId, List<OrderStatus> statuses);

    List<Order> findByCourierIdAndStatusInOrderByDeliverAt(long courierId, List<OrderStatus> statuses);

    List<Order> findByCourierIdAndStatusOrderByDeliveredAtDesc(long courierId, OrderStatus status);

    /** SCRUM-49: the courier's last delivery tells where the bike was then. */
    Optional<Order> findFirstByCourierIdAndStatusOrderByDeliveredAtDesc(long courierId, OrderStatus status);

    /** US4.1: by pickup time; same time, by creation. */
    List<Order> findByVendorIdAndStatusInOrderByDeliverAtAscCreatedAtAsc(long vendorId, List<OrderStatus> statuses);

    /** US11.1: ready and delivery times of the orders delivered in {@code [from, to)}, in one query. */
    @Query("select new pt.ua.cantinago.orders.domain.DeliveryTimes(o.readyAt, o.deliveredAt) from Order o"
            + " where o.deliveredAt >= :from and o.deliveredAt < :to")
    List<DeliveryTimes> findDeliveryTimes(Instant from, Instant to);

    /** US11.1: orders created in {@code [from, to)}. */
    long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);

    /** US11.1: orders created in {@code [from, to)} that are now in {@code status}. */
    long countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(OrderStatus status, Instant from, Instant to);
}
