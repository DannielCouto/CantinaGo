package pt.ua.cantinago.backoffice;

import java.time.Instant;
import java.time.YearMonth;
import java.util.List;

/**
 * US11.1 and US11.3: the service manager's indicators for a month, over {@code [from, to)}. Rates are
 * between 0 and 1; rates and averages are null when there is nothing to divide by.
 */
public record Kpis(YearMonth month, Instant from, Instant to, Service service, Fleet fleet) {

    public record Service(long deliveries, Double averageDeliveryMinutes, long ordersCreated, long cancelled,
            Double cancellationRate) {}

    public record Fleet(long ebikes, long availableNow, Double availabilityNow, Double utilisation,
            long rentals, List<DailyCount> rentalsPerDay,
            long ticketsClosed, long ticketsWithinSla, Double slaCompliance,
            Double averageRepairMinutes, Long maxRepairMinutes, List<LateTicket> lateTickets) {}
}
