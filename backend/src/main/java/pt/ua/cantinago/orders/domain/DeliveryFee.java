package pt.ua.cantinago.orders.domain;

import java.math.BigDecimal;
import pt.ua.cantinago.backoffice.OrderRules;

/** BR13: the delivery fee depends on the zone of the delivery location. */
public final class DeliveryFee {

    private DeliveryFee() {}

    public static BigDecimal of(DeliveryLocation location, OrderRules rules) {
        return location.getKind() == LocationKind.CAMPUS ? rules.campusFee() : rules.addressFee();
    }
}
