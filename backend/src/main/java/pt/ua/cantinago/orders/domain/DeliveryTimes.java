package pt.ua.cantinago.orders.domain;

import java.time.Instant;

/** US11.1: when a delivered order was ready and when it was delivered, without loading the order. */
public record DeliveryTimes(Instant readyAt, Instant deliveredAt) {}
