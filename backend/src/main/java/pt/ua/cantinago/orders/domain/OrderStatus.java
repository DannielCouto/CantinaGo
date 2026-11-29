package pt.ua.cantinago.orders.domain;

/** Order lifecycle (Product Specs 3.3). */
public enum OrderStatus {
    AWAITING_PAYMENT,
    PAID,
    READY,
    ASSIGNED,
    PICKED_UP,
    DELIVERED,
    CANCELLED
}
