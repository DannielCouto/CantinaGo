package pt.ua.cantinago.orders.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByCustomerIdOrderByCreatedAtDesc(long customerId);

    /** US4.1: by pickup time; same time, by creation. */
    List<Order> findByVendorIdAndStatusInOrderByDeliverAtAscCreatedAtAsc(long vendorId, List<OrderStatus> statuses);
}
