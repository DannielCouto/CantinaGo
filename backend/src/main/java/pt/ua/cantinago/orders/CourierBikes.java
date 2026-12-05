package pt.ua.cantinago.orders;

import java.util.Optional;
import pt.ua.cantinago.fleet.domain.EBikeType;

/** BR8, BR18: what orders needs to know about the courier's e-bike, without depending on rentals' internals. */
public interface CourierBikes {

    /** The type of the e-bike the courier has in use, if any. */
    Optional<EBikeType> typeInUse(long courierId);

    /** The e-bike in use with its battery and last known position (null when unknown). */
    Optional<BikeInUse> bikeInUse(long courierId);

    /** {@code positionAt}: when the bike was known to be at that position (null when unknown). */
    record BikeInUse(EBikeType type, int battery, Double latitude, Double longitude, java.time.Instant positionAt) {}
}
