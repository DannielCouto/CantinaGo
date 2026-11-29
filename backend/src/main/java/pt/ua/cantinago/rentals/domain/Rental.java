package pt.ua.cantinago.rentals.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A use of an e-bike by a courier, from unlock to return (US7.1, US7.5). */
@Entity
@Table(name = "rentals")
public class Rental {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long courierId;
    private long ebikeId;
    private String ebikeCode;
    private Long startStationId;
    private Instant startedAt;

    /** BR2: the maximum duration in force when the rental started. */
    private int maxRentalMinutes;

    private Long endStationId;
    private Instant endedAt;

    @Enumerated(EnumType.STRING)
    private RentalStatus status;

    protected Rental() {
        // JPA
    }

    public Rental(long courierId, long ebikeId, String ebikeCode, Long startStationId, Instant startedAt,
            int maxRentalMinutes) {
        this.courierId = courierId;
        this.ebikeId = ebikeId;
        this.ebikeCode = ebikeCode;
        this.startStationId = startStationId;
        this.startedAt = startedAt;
        this.maxRentalMinutes = maxRentalMinutes;
        this.status = RentalStatus.ACTIVE;
    }

    /** Ends the use at a station. */
    public void end(long stationId, Instant at) {
        if (status != RentalStatus.ACTIVE) {
            throw new IllegalStateException("rental is already " + status);
        }
        endStationId = stationId;
        endedAt = at;
        status = RentalStatus.ENDED;
    }

    /** US7.2: the use is cancelled; the bike went back to the start station. */
    public void cancel(Instant at) {
        if (status != RentalStatus.ACTIVE) {
            throw new IllegalStateException("rental is already " + status);
        }
        endStationId = startStationId;
        endedAt = at;
        status = RentalStatus.CANCELLED;
    }

    public Long getId() {
        return id;
    }

    public long getCourierId() {
        return courierId;
    }

    public long getEbikeId() {
        return ebikeId;
    }

    public String getEbikeCode() {
        return ebikeCode;
    }

    public Long getStartStationId() {
        return startStationId;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public int getMaxRentalMinutes() {
        return maxRentalMinutes;
    }

    public Long getEndStationId() {
        return endStationId;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public RentalStatus getStatus() {
        return status;
    }
}
