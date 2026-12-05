package pt.ua.cantinago.orders;

import java.util.Map;
import pt.ua.cantinago.orders.domain.GeoPoint;

/** US6.3: where the points of sale are, without depending on catalog's internals. */
public interface VendorPositions {

    /** The known positions by vendor id; a vendor without coordinates is absent. */
    Map<Long, GeoPoint> all();
}
