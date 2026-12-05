package pt.ua.cantinago.backoffice;

import org.springframework.stereotype.Service;

/** US5.3: couriers expected per hour, against the minimum in the delivery rules. */
@Service
public class CourierCoverageService {

    private final FreeTimeSource freeTime;
    private final OrderRulesService rules;

    public CourierCoverageService(FreeTimeSource freeTime, OrderRulesService rules) {
        this.freeTime = freeTime;
        this.rules = rules;
    }

    public CourierCoverage current() {
        return CourierCoverage.of(freeTime.slots(), rules.current().minCouriersPerHour());
    }
}
