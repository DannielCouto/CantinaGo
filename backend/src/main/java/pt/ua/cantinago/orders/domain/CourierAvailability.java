package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** SCRUM-44 (US5.1): whether the courier wants order offers, and since when. */
@Entity
@Table(name = "courier_availability")
public class CourierAvailability {

    @Id
    private Long courierId;

    private boolean available;
    private Instant changedAt;

    protected CourierAvailability() {
        // JPA
    }

    public static CourierAvailability of(long courierId, boolean available, Instant changedAt) {
        CourierAvailability a = new CourierAvailability();
        a.courierId = courierId;
        a.available = available;
        a.changedAt = changedAt;
        return a;
    }

    /** A courier who never switched on: unavailable, never changed. Not persisted. */
    public static CourierAvailability never(long courierId) {
        return of(courierId, false, null);
    }

    /** Switches to {@code on}; switching to the current state keeps the time it was switched. */
    public void switchTo(boolean on, Instant at) {
        if (on != available || changedAt == null) {
            available = on;
            changedAt = at;
        }
    }

    public long getCourierId() {
        return courierId;
    }

    public boolean isAvailable() {
        return available;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
