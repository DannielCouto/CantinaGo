package pt.ua.cantinago.rentals.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;

/** A courier's hold on an e-bike before the use starts (US7.1, BR6, BR7). */
@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long courierId;
    private long ebikeId;
    private String ebikeCode;
    private Instant createdAt;
    private Instant expiresAt;

    @Enumerated(EnumType.STRING)
    private ReservationStatus status;

    protected Reservation() {
        // JPA
    }

    public Reservation(long courierId, long ebikeId, String ebikeCode, Instant createdAt, Duration window) {
        this.courierId = courierId;
        this.ebikeId = ebikeId;
        this.ebikeCode = ebikeCode;
        this.createdAt = createdAt;
        this.expiresAt = createdAt.plus(window);
        this.status = ReservationStatus.ACTIVE;
    }

    /** BR6: expired once the window has fully passed (at exactly 15 minutes it has expired). */
    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public void cancel() {
        end(ReservationStatus.CANCELLED);
    }

    public void expire() {
        end(ReservationStatus.EXPIRED);
    }

    public void convert() {
        end(ReservationStatus.CONVERTED);
    }

    private void end(ReservationStatus to) {
        if (status != ReservationStatus.ACTIVE) {
            throw new IllegalStateException("reservation is already " + status);
        }
        status = to;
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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public ReservationStatus getStatus() {
        return status;
    }
}
