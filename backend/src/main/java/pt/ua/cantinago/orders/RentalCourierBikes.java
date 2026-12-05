package pt.ua.cantinago.orders;

import java.util.Optional;
import org.springframework.stereotype.Component;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.fleet.domain.Station;
import pt.ua.cantinago.rentals.RentalService;

/** {@link CourierBikes} from the courier's active rental and the fleet (BR8, BR18). */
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

    /** Where telemetry last put the bike, else the station where the use started. */
    @Override
    public Optional<BikeInUse> bikeInUse(long courierId) {
        return rentals.findActiveRental(courierId).flatMap(r -> fleet.findEBike(r.getEbikeId()).map(b -> {
            Double lat = b.getLatitude();
            Double lon = b.getLongitude();
            if ((lat == null || lon == null) && r.getStartStationId() != null) {
                Optional<Station> start = fleet.findStation(r.getStartStationId());
                lat = start.map(Station::getLatitude).orElse(null);
                lon = start.map(Station::getLongitude).orElse(null);
            }
            return new BikeInUse(b.getType(), b.getBattery(), lat, lon);
        }));
    }
}
