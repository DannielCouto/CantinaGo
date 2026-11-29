package pt.ua.cantinago.orders.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import pt.ua.cantinago.backoffice.OrderRules;

/** BR15: delivery at least the minimum lead time ahead, and no later than the end of the next working day. */
public final class LeadTime {

    private LeadTime() {}

    public static boolean accepts(LocalDateTime now, LocalDateTime deliverAt, OrderRules rules) {
        boolean farEnough = !deliverAt.isBefore(now.plusMinutes(rules.minLeadMinutes()));
        boolean soonEnough = deliverAt.isBefore(nextWorkingDay(now.toLocalDate()).plusDays(1).atStartOfDay());
        return farEnough && soonEnough;
    }

    static LocalDate nextWorkingDay(LocalDate day) {
        LocalDate next = day.plusDays(1);
        while (next.getDayOfWeek() == DayOfWeek.SATURDAY || next.getDayOfWeek() == DayOfWeek.SUNDAY) {
            next = next.plusDays(1);
        }
        return next;
    }
}
