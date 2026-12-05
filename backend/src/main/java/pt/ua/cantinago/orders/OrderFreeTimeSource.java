package pt.ua.cantinago.orders;

import java.util.List;
import org.springframework.stereotype.Component;
import pt.ua.cantinago.backoffice.CourierSlot;
import pt.ua.cantinago.backoffice.FreeTimeSource;

/** {@link FreeTimeSource} over the couriers' free time (SCRUM-45). */
@Component
public class OrderFreeTimeSource implements FreeTimeSource {

    private final FreeTimeService freeTime;

    public OrderFreeTimeSource(FreeTimeService freeTime) {
        this.freeTime = freeTime;
    }

    @Override
    public List<CourierSlot> slots() {
        return freeTime.all().entrySet().stream()
                .flatMap(e -> e.getValue().stream().map(s -> new CourierSlot(e.getKey(), s.day(), s.start(), s.end())))
                .toList();
    }
}
