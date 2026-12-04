package pt.ua.cantinago.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalTime;

/** A period of the day in which a point of sale serves, both ends included (BR16). */
@Embeddable
public record ServiceWindow(@Column(name = "opens_at") LocalTime opensAt, @Column(name = "closes_at") LocalTime closesAt) {

    public ServiceWindow {
        if (opensAt == null || closesAt == null || !opensAt.isBefore(closesAt)) {
            throw new IllegalArgumentException("a window opens before it closes");
        }
    }

    public boolean contains(LocalTime t) {
        return !t.isBefore(opensAt) && !t.isAfter(closesAt);
    }
}
