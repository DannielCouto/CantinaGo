package pt.ua.cantinago.orders.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import pt.ua.cantinago.orders.PaymentMethod;
import pt.ua.cantinago.orders.domain.LocationKind;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderLine;
import pt.ua.cantinago.orders.domain.OrderStatus;

/**
 * The customer's view of an order. It carries the delivery code the customer gives the courier
 * (US3.7), never the pickup token, which is the courier's (US4.3).
 */
public record OrderDto(Long id, long vendorId, String vendorName, OrderStatus status, List<OrderLine> lines,
        LocationKind locationKind, String location, Instant deliverAt, Instant createdAt, BigDecimal itemsTotal,
        BigDecimal deliveryFee, BigDecimal tip, BigDecimal total, PaymentMethod paymentMethod, String deliveryCode) {

    static OrderDto from(Order o) {
        return new OrderDto(o.getId(), o.getVendorId(), o.getVendorName(), o.getStatus(), o.getLines(),
                o.getLocation().getKind(), o.getLocation().describe(), o.getDeliverAt(), o.getCreatedAt(),
                o.getItemsTotal(), o.getDeliveryFee(), o.getTip(), o.total(), o.getPaymentMethod(), o.getDeliveryCode());
    }
}
