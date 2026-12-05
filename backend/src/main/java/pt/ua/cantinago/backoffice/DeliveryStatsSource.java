package pt.ua.cantinago.backoffice;

import java.time.Instant;

/** US11.1: delivery figures for {@code [from, to)}, provided by the orders module. */
public interface DeliveryStatsSource {

    DeliveryStats deliveryStats(Instant from, Instant to);
}
