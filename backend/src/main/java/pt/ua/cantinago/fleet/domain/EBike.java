package pt.ua.cantinago.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "ebikes")
public class EBike {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String code;

    @Enumerated(EnumType.STRING)
    private EBikeType type;

    @Enumerated(EnumType.STRING)
    private EBikeStatus status;

    private int battery;
    private Double latitude;
    private Double longitude;
    private boolean locked;
    private Instant lastTelemetryAt;

    /** A maintenance ticket arrived while the bike was in use: it goes to maintenance on return. */
    private boolean maintenancePending;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "station_id")
    private Station station;

    protected EBike() {
        // JPA
    }

    public EBike(String code, EBikeType type, EBikeStatus status, int battery, Station station) {
        this.code = code;
        this.type = type;
        this.status = status;
        this.battery = battery;
        this.station = station;
        this.locked = true;
    }

    /**
     * BR1: an e-bike can only be reserved or unlocked when it is available and its battery is at
     * or above the minimum.
     */
    public boolean isReservable(int minBattery) {
        return status == EBikeStatus.AVAILABLE && battery >= minBattery;
    }

    /** BR1: available → reserved. */
    public void reserve(int minBattery) {
        requireReservable(minBattery);
        status = EBikeStatus.RESERVED;
    }

    /** BR6: reserved → available when a reservation expires or is cancelled. */
    public void releaseReservation() {
        if (status == EBikeStatus.RESERVED) {
            status = EBikeStatus.AVAILABLE;
        }
    }

    /**
     * Starts a use: reserved → in use for the courier holding the reservation, or available → in use
     * when the bike is reservable (BR1). The bike leaves its station and the lock opens.
     */
    public void unlock(int minBattery, boolean reservedByCaller) {
        if (status == EBikeStatus.RESERVED && !reservedByCaller) {
            throw new EBikeNotAvailableException(code, "is reserved by another courier");
        }
        if (status != EBikeStatus.RESERVED) {
            requireReservable(minBattery);
        }
        status = EBikeStatus.IN_USE;
        locked = false;
        station = null;
    }

    /** End of a use: in use → available, docked and locked at the station (BR3 checked by the caller). */
    public void returnTo(Station dock) {
        if (status != EBikeStatus.IN_USE) {
            throw new EBikeNotAvailableException(code, "is not in use (" + status + ")");
        }
        status = maintenancePending ? EBikeStatus.MAINTENANCE : EBikeStatus.AVAILABLE;
        maintenancePending = false;
        station = dock;
        locked = true;
    }

    /**
     * Lifecycle 3.3: available or reserved → maintenance (deactivation, courier report or BR12
     * fault). A bike in use stays with the courier and goes to maintenance when returned.
     *
     * @return true when the status changed now
     */
    public boolean withdrawForMaintenance() {
        switch (status) {
            case AVAILABLE, RESERVED -> {
                status = EBikeStatus.MAINTENANCE;
                return true;
            }
            case IN_USE -> {
                maintenancePending = true;
                return false;
            }
            case MAINTENANCE -> {
                return false;
            }
            default -> throw new EBikeNotAvailableException(code, "is retired");
        }
    }

    /** US7.8: the operator deactivates a docked bike (→ maintenance). Never one in use. */
    public void deactivate() {
        if (status == EBikeStatus.IN_USE || status == EBikeStatus.RETIRED) {
            throw new EBikeNotAvailableException(code, "cannot be deactivated while " + status);
        }
        status = EBikeStatus.MAINTENANCE;
    }

    /** US7.8: the operator puts a bike in maintenance back in service. */
    public void activate() {
        if (status != EBikeStatus.MAINTENANCE) {
            throw new EBikeNotAvailableException(code, "is not in maintenance (" + status + ")");
        }
        status = EBikeStatus.AVAILABLE;
    }

    /** US7.8: final state; the bike leaves its station. Not while in use. */
    public void retire() {
        if (status == EBikeStatus.IN_USE || status == EBikeStatus.RETIRED) {
            throw new EBikeNotAvailableException(code, "cannot be retired while " + status);
        }
        status = EBikeStatus.RETIRED;
        station = null;
        maintenancePending = false;
    }

    /**
     * SCRUM-1130 (US7.13): the operator takes a docked bike (available or in maintenance) to another
     * station; its status does not change. Room at the destination (BR3) is checked by the caller.
     *
     * @return the station it was at
     */
    public Station moveTo(Station destination) {
        if (status != EBikeStatus.AVAILABLE && status != EBikeStatus.MAINTENANCE) {
            throw new EBikeNotAvailableException(code, "cannot be moved while " + status);
        }
        if (station == destination || (station != null && station.getId() != null
                && station.getId().equals(destination.getId()))) {
            throw new IllegalArgumentException("E-bike " + code + " is already at " + destination.getName());
        }
        Station from = station;
        station = destination;
        return from;
    }

    /** Lifecycle 3.3: maintenance → available when the ticket is closed. Other states are left alone. */
    public void restoreToService() {
        if (status == EBikeStatus.MAINTENANCE) {
            status = EBikeStatus.AVAILABLE;
        }
    }

    public boolean isMaintenancePending() {
        return maintenancePending;
    }

    private void requireReservable(int minBattery) {
        if (status != EBikeStatus.AVAILABLE) {
            throw new EBikeNotAvailableException(code, "is not available (" + status + ")");
        }
        if (battery < minBattery) {
            throw new EBikeNotAvailableException(code, "has " + battery + " % battery, below the minimum of "
                    + minBattery + " %");
        }
    }

    /** Applies a telemetry reading. Null fields mean "not reported" and keep the current value. */
    public void applyTelemetry(int battery, Double latitude, Double longitude, Boolean locked, Instant at) {
        if (battery < 0 || battery > 100) {
            throw new IllegalArgumentException("battery must be between 0 and 100, got " + battery);
        }
        this.battery = battery;
        if (latitude != null && longitude != null) {
            this.latitude = latitude;
            this.longitude = longitude;
        }
        if (locked != null) {
            this.locked = locked;
        }
        this.lastTelemetryAt = at;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public EBikeType getType() {
        return type;
    }

    public EBikeStatus getStatus() {
        return status;
    }

    public void setStatus(EBikeStatus status) {
        this.status = status;
    }

    public int getBattery() {
        return battery;
    }

    public void setBattery(int battery) {
        this.battery = battery;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public boolean isLocked() {
        return locked;
    }

    public Instant getLastTelemetryAt() {
        return lastTelemetryAt;
    }

    public Station getStation() {
        return station;
    }
}
