package pt.ua.cantinago.orders;

import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import pt.ua.cantinago.catalog.CatalogService;
import pt.ua.cantinago.orders.domain.GeoPoint;

/** {@link VendorPositions} from the catalog. */
@Component
public class CatalogVendorPositions implements VendorPositions {

    private final CatalogService catalog;

    public CatalogVendorPositions(CatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public Map<Long, GeoPoint> all() {
        return catalog.vendors().stream()
                .filter(v -> v.getLatitude() != null && v.getLongitude() != null)
                .collect(Collectors.toMap(v -> v.getId(), v -> new GeoPoint(v.getLatitude(), v.getLongitude())));
    }
}
