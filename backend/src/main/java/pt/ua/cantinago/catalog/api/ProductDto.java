package pt.ua.cantinago.catalog.api;

import java.math.BigDecimal;
import pt.ua.cantinago.catalog.domain.Product;

/** {@code available} is false when sold out (US2.2): it cannot go to the cart. */
public record ProductDto(Long id, long vendorId, String name, String description, BigDecimal price, boolean available) {

    static ProductDto from(Product p) {
        return new ProductDto(p.getId(), p.getVendorId(), p.getName(), p.getDescription(), p.getPrice(), !p.isSoldOut());
    }
}
