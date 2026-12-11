package pt.ua.cantinago.fleet.gbfs;

import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.backoffice.OrderRulesService;
import pt.ua.cantinago.backoffice.UsageRulesService;
import pt.ua.cantinago.fleet.FleetService;

/** SCRUM-1131 (US8.4): the fleet as it is now, for the public GBFS feed. */
@Service
public class GbfsService {

    private final FleetService fleet;
    private final UsageRulesService usageRules;
    private final OrderRulesService orderRules;
    private final Clock clock;

    public GbfsService(FleetService fleet, UsageRulesService usageRules, OrderRulesService orderRules, Clock clock) {
        this.fleet = fleet;
        this.usageRules = usageRules;
        this.orderRules = orderRules;
        this.clock = clock;
    }

    /** @param baseUrl where the client reaches the feeds, without the trailing slash */
    @Transactional(readOnly = true)
    public GbfsFeed feed(String baseUrl) {
        return new GbfsFeed(fleet.listStations(), fleet.allEBikes(), usageRules.current().minBattery(),
                orderRules.current().kmPerBatteryPercent(), clock.instant(), baseUrl);
    }
}
