package pt.ua.cantinago.fleet;

import java.util.EnumSet;
import org.springframework.stereotype.Component;
import pt.ua.cantinago.backoffice.FleetStats;
import pt.ua.cantinago.backoffice.FleetStatsSource;
import pt.ua.cantinago.fleet.domain.EBikeRepository;
import pt.ua.cantinago.fleet.domain.EBikeStatus;

/** US11.3: the fleet right now, for the indicators: retired e-bikes are out, those in maintenance unavailable. */
@Component
public class FleetAvailabilityStats implements FleetStatsSource {

    private final EBikeRepository ebikes;

    public FleetAvailabilityStats(EBikeRepository ebikes) {
        this.ebikes = ebikes;
    }

    @Override
    public FleetStats fleetStats() {
        return new FleetStats(ebikes.countByStatusNot(EBikeStatus.RETIRED),
                ebikes.countByStatusNotIn(EnumSet.of(EBikeStatus.RETIRED, EBikeStatus.MAINTENANCE)));
    }
}
