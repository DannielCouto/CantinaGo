package pt.ua.cantinago.orders;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.orders.domain.BuildingRepository;
import pt.ua.cantinago.orders.domain.DeliveryLocation;
import pt.ua.cantinago.orders.domain.Directions;
import pt.ua.cantinago.orders.domain.Order;

/** SCRUM-52 (US8.2): leads the courier up to the entrance of the building, not just to its middle. */
@Service
public class DirectionsService {

    private final BuildingRepository buildings;

    public DirectionsService(BuildingRepository buildings) {
        this.buildings = buildings;
    }

    /**
     * A campus order goes to the entrance of its building; an address, or a building without a known
     * entrance, to the place stored with the order.
     */
    @Transactional(readOnly = true)
    public Directions to(Order order) {
        DeliveryLocation where = order.getLocation();
        Directions stored = new Directions(where.getLatitude(), where.getLongitude(), null);
        if (where.getBuildingId() == null) {
            return stored;
        }
        return buildings.findById(where.getBuildingId())
                .map(b -> b.getEntrance() == null
                        ? new Directions(b.getLatitude(), b.getLongitude(), null)
                        : new Directions(b.getEntrance().latitude(), b.getEntrance().longitude(),
                                b.getEntrance().note()))
                .orElse(stored);
    }
}
