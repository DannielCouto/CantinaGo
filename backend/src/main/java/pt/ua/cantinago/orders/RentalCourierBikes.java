package pt.ua.cantinago.orders;

import java.util.Optional;
import org.springframework.stereotype.Component;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.rentals.RentalService;

/** {@link CourierBikes} from the courier's active rental and the fleet. */
@Component
public class RentalCourierBikes implements CourierBikes {

    private final RentalService rentals;
    private final FleetService fleet;

    public RentalCourierBikes(RentalService rentals, FleetService fleet) {
        this.rentals = rentals;
        this.fleet = fleet;
    }

    @Override
    public Optional<EBikeType> typeInUse(long courierId) {
        return rentals.findActiveRental(courierId).map(r -> fleet.typeOf(r.getEbikeId()));
    }
}
