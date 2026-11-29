package pt.ua.cantinago.orders;

import java.util.Optional;
import pt.ua.cantinago.fleet.domain.EBikeType;

/** BR8: what orders needs to know about the courier's e-bike, without depending on rentals' internals. */
public interface CourierBikes {

    /** The type of the e-bike the courier has in use, if any. */
    Optional<EBikeType> typeInUse(long courierId);
}
