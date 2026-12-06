package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.LocalTime;

/** US5.2: one stored slot of a courier's weekly free time. */
@Entity
@Table(name = "courier_free_time")
public class FreeTime {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long courierId;

    /** ISO day of week, Monday = 1. */
    private int dayOfWeek;

    private LocalTime startsAt;
    private LocalTime endsAt;

    protected FreeTime() {
        // JPA
    }

    public static FreeTime of(long courierId, WeeklySlot slot) {
        FreeTime f = new FreeTime();
        f.courierId = courierId;
        f.dayOfWeek = slot.day().getValue();
        f.startsAt = slot.start();
        f.endsAt = slot.end();
        return f;
    }

    public long getCourierId() {
        return courierId;
    }

    public WeeklySlot toSlot() {
        return new WeeklySlot(DayOfWeek.of(dayOfWeek), startsAt, endsAt);
    }
}
