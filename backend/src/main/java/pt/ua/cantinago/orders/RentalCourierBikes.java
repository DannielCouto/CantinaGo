package pt.ua.cantinago.orders;

import java.time.Instant;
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

    /**
     * Where telemetry put the bike during this use, else the station where the use started: a position
     * reported before the use is stale, the bike was docked since.
     */
    @Override
    public Optional<BikeInUse> bikeInUse(long courierId) {
        return rentals.findActiveRental(courierId).flatMap(r -> fleet.findEBike(r.getEbikeId()).map(b -> {
            Instant reported = b.getLastTelemetryAt();
            if (b.getLatitude() != null && b.getLongitude() != null && reported != null
                    && !reported.isBefore(r.getStartedAt())) {
                return new BikeInUse(b.getType(), b.getBattery(), b.getLatitude(), b.getLongitude(), reported);
            }
            Optional<Station> start = r.getStartStationId() == null ? Optional.empty()
                    : fleet.findStation(r.getStartStationId());
            return new BikeInUse(b.getType(), b.getBattery(), start.map(Station::getLatitude).orElse(null),
                    start.map(Station::getLongitude).orElse(null), r.getStartedAt());
        }));
    }
}
