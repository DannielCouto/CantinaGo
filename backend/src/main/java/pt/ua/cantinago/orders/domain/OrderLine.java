package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/** A product in an order, with the name and price it had when ordered. */
@Embeddable
public record OrderLine(long productId, String productName, BigDecimal unitPrice, int quantity) {

    public BigDecimal subtotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
