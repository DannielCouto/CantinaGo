package pt.ua.cantinago.orders;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.orders.domain.FreeTime;
import pt.ua.cantinago.orders.domain.FreeTimeRepository;
import pt.ua.cantinago.orders.domain.WeeklySlot;

/** US5.2: the courier's weekly free time. A plan for SCRUM-46; offers follow the availability switch. */
@Service
public class FreeTimeService {

    private final FreeTimeRepository repository;

    public FreeTimeService(FreeTimeRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<WeeklySlot> mine(long courierId) {
        return repository.findByCourierIdOrderByDayOfWeekAscStartsAtAsc(courierId).stream().map(FreeTime::toSlot).toList();
    }

    /**
     * Replaces the whole week; a week that breaks the rules leaves the old one as it was. The courier is
     * locked first, so two saves at once run one after the other instead of merging two weeks.
     */
    @Transactional
    public List<WeeklySlot> replace(long courierId, List<WeeklySlot> week) {
        WeeklySlot.checkWeek(week);
        repository.lockCourier(courierId);
        repository.deleteByCourierId(courierId);
        repository.flush();
        repository.saveAll(week.stream().map(s -> FreeTime.of(courierId, s)).toList());
        return mine(courierId);
    }

    /** SCRUM-46: every courier's week. */
    @Transactional(readOnly = true)
    public Map<Long, List<WeeklySlot>> all() {
        return repository.findAll().stream().collect(Collectors.groupingBy(FreeTime::getCourierId,
                Collectors.mapping(FreeTime::toSlot, Collectors.toList())));
    }
}
