package pt.ua.cantinago.orders;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.backoffice.CourierSlot;
import pt.ua.cantinago.backoffice.FreeTimeSource;

/**
 * {@link FreeTimeSource} over the couriers' free time (SCRUM-45). Only current couriers count: someone whose
 * courier role was removed keeps their stored free time, but is no longer expected.
 */
@Component
public class OrderFreeTimeSource implements FreeTimeSource {

    private final FreeTimeService freeTime;
    private final AccountService accounts;

    public OrderFreeTimeSource(FreeTimeService freeTime, AccountService accounts) {
        this.freeTime = freeTime;
        this.accounts = accounts;
    }

    @Override
    public List<CourierSlot> slots() {
        Set<Long> couriers = accounts.usersWithRole(Role.COURIER).stream().map(UserAccount::getId)
                .collect(Collectors.toSet());
        return freeTime.all().entrySet().stream()
                .filter(e -> couriers.contains(e.getKey()))
                .flatMap(e -> e.getValue().stream().map(s -> new CourierSlot(e.getKey(), s.day(), s.start(), s.end())))
                .toList();
    }
}
