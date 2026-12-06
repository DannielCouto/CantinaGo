package pt.ua.cantinago.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * SCRUM-1130 (US7.13): an e-bike taken from one station to another to balance the offer. Codes and
 * names are kept as they were at the time.
 */
@Entity
@Table(name = "ebike_moves")
public class EBikeMove {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long ebikeId;
    private String ebikeCode;
    private long fromStationId;
    private String fromStationName;
    private long toStationId;
    private String toStationName;
    private Instant movedAt;
    private long movedBy;

    protected EBikeMove() {
        // JPA
    }

    public EBikeMove(EBike bike, Station from, Station to, Instant movedAt, long movedBy) {
        this.ebikeId = bike.getId() == null ? 0 : bike.getId();
        this.ebikeCode = bike.getCode();
        this.fromStationId = from.getId();
        this.fromStationName = from.getName();
        this.toStationId = to.getId();
        this.toStationName = to.getName();
        this.movedAt = movedAt;
        this.movedBy = movedBy;
    }

    public Long getId() {
        return id;
    }

    public long getEbikeId() {
        return ebikeId;
    }

    public String getEbikeCode() {
        return ebikeCode;
    }

    public long getFromStationId() {
        return fromStationId;
    }

    public String getFromStationName() {
        return fromStationName;
    }

    public long getToStationId() {
        return toStationId;
    }

    public String getToStationName() {
        return toStationName;
    }

    public Instant getMovedAt() {
        return movedAt;
    }

    public long getMovedBy() {
        return movedBy;
    }
}
