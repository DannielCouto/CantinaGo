package pt.ua.cantinago.backoffice;

/** US11.1: what the orders module reports for a period; the average is null without deliveries. */
public record DeliveryStats(long deliveries, Double averageDeliveryMinutes, long ordersCreated, long cancelled) {}
