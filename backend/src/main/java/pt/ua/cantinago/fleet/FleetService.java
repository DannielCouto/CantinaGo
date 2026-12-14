package pt.ua.cantinago.fleet;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.hibernate.Hibernate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.backoffice.UsageRulesService;
import pt.ua.cantinago.fleet.domain.EBike;
import pt.ua.cantinago.fleet.domain.EBikeMove;
import pt.ua.cantinago.fleet.domain.EBikeMoveRepository;
import pt.ua.cantinago.fleet.domain.EBikeRepository;
import pt.ua.cantinago.fleet.domain.EBikeStatus;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.fleet.domain.Station;
import pt.ua.cantinago.fleet.domain.StationRepository;

@Service
public class FleetService {

    private static final Logger log = LoggerFactory.getLogger(FleetService.class);

    private final StationRepository stations;
    private final EBikeRepository ebikes;
    private final UsageRulesService rules;
    private final ApplicationEventPublisher events;
    private final EBikeMoveRepository moves;
    private final Clock clock;

    public FleetService(StationRepository stations, EBikeRepository ebikes, UsageRulesService rules,
            ApplicationEventPublisher events, EBikeMoveRepository moves, Clock clock) {
        this.stations = stations;
        this.ebikes = ebikes;
        this.rules = rules;
        this.events = events;
        this.moves = moves;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Station> listStations() {
        return stations.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<Station> findStation(long id) {
        return stations.findById(id);
    }

    /** US7.4: e-bikes a courier can pick up at a station (BR1), optionally filtered by type. */
    @Transactional(readOnly = true)
    public List<EBike> reservableEBikes(long stationId, EBikeType type) {
        int minBattery = rules.current().minBattery();
        return ebikes.findByStationIdOrderByCode(stationId).stream()
                .filter(b -> b.isReservable(minBattery))
                .filter(b -> type == null || b.getType() == type)
                .toList();
    }

    /** US7.7: the operator registers a station. */
    @Transactional
    public Station registerStation(String name, double latitude, double longitude, int capacity) {
        if (stations.existsByNameIgnoreCase(name)) {
            throw new AlreadyRegisteredException("Station " + name);
        }
        return stations.save(new Station(name, latitude, longitude, capacity));
    }

    /** US7.7: the operator registers an e-bike, available and charged, at a station with room (BR3). */
    @Transactional
    public EBike registerEBike(String code, EBikeType type, long stationId) {
        if (ebikes.existsByCode(code)) {
            throw new AlreadyRegisteredException("E-bike " + code);
        }
        Station station = lockWithRoom(stationId);
        return ebikes.save(new EBike(code, type, EBikeStatus.AVAILABLE, 100, station));
    }

    /** BR8: the type of an e-bike (normal or cargo). */
    @Transactional(readOnly = true)
    public EBikeType typeOf(long ebikeId) {
        return ebikes.findById(ebikeId).map(EBike::getType).orElseThrow(() -> new EBikeNotFoundException("#" + ebikeId));
    }

    /** SCRUM-49: an e-bike with its battery and last known position. */
    @Transactional(readOnly = true)
    public Optional<EBike> findEBike(long ebikeId) {
        return ebikes.findById(ebikeId);
    }

    /** US7.3: the whole fleet, for the operator and the service manager. */
    @Transactional(readOnly = true)
    public List<EBike> allEBikes() {
        return ebikes.findAllByOrderByCode();
    }

    /** US7.8: available or reserved → maintenance. Refused for a bike in use. */
    @Transactional
    public EBike deactivate(String code) {
        return changeLifecycle(code, EBike::deactivate);
    }

    /** US7.8: maintenance → available. */
    @Transactional
    public EBike activate(String code) {
        return changeLifecycle(code, EBike::activate);
    }

    /** US7.8: → retired (final). Refused for a bike in use. */
    @Transactional
    public EBike retire(String code) {
        return changeLifecycle(code, EBike::retire);
    }

    private EBike changeLifecycle(String code, Consumer<EBike> change) {
        EBike bike = lock(code);
        boolean wasReserved = bike.getStatus() == EBikeStatus.RESERVED;
        change.accept(bike);
        if (wasReserved) {
            events.publishEvent(new EBikeWithdrawnEvent(bike.getId(), bike.getCode()));
        }
        // The response shows the station, after the transaction has closed.
        Hibernate.initialize(bike.getStation());
        return bike;
    }

    /** BR3: locks the station and checks it has a free dock. */
    private Station lockWithRoom(long stationId) {
        Station station = stations.findByIdForUpdate(stationId)
                .orElseThrow(() -> new StationNotFoundException(stationId));
        if (ebikes.countByStationIdAndStatusNot(stationId, EBikeStatus.RETIRED) >= station.getCapacity()) {
            throw new StationFullException(station.getName());
        }
        return station;
    }

    /**
     * US7.14: the service manager sets a station's capacity. It may go below the current
     * occupancy; the station then refuses returns until it has room (BR3).
     */
    @Transactional
    public Station changeCapacity(long stationId, int capacity) {
        Station station = stations.findById(stationId).orElseThrow(() -> new StationNotFoundException(stationId));
        station.setCapacity(capacity); // managed entity: flushed on commit
        return station;
    }

    /** US7.1, BR1: available → reserved. */
    @Transactional
    public BikeRef reserve(String code) {
        EBike bike = lock(code);
        bike.reserve(rules.current().minBattery());
        return ref(bike, bike.getStation());
    }

    /** BR6: the reservation ended without a use, so the bike is available again. */
    @Transactional
    public void releaseReservation(long ebikeId) {
        ebikes.findByIdForUpdate(ebikeId).ifPresent(EBike::releaseReservation);
    }

    /** US7.1: starts a use. The returned station is where the bike was picked up. */
    @Transactional
    public BikeRef unlock(String code, boolean reservedByCaller) {
        EBike bike = lock(code);
        Station pickedUpAt = bike.getStation();
        bike.unlock(rules.current().minBattery(), reservedByCaller);
        return ref(bike, pickedUpAt);
    }

    /** US7.5, BR3: ends a use at a station with a free dock. */
    @Transactional
    public void returnBike(long ebikeId, long stationId) {
        Station station = lockWithRoom(stationId);
        EBike bike = ebikes.findByIdForUpdate(ebikeId).orElseThrow(() -> new EBikeNotFoundException("#" + ebikeId));
        bike.returnTo(station);
    }

    /** US7.10, BR12: takes the bike out of service (or flags it, if in use). */
    @Transactional
    public BikeRef withdrawForMaintenance(String code) {
        EBike bike = lock(code);
        Station station = bike.getStation();
        boolean wasReserved = bike.getStatus() == EBikeStatus.RESERVED;
        bike.withdrawForMaintenance();
        if (wasReserved) {
            events.publishEvent(new EBikeWithdrawnEvent(bike.getId(), bike.getCode()));
        }
        return ref(bike, station);
    }

    /** US7.11: the ticket is closed, the bike is available again. */
    @Transactional
    public void restoreToService(long ebikeId) {
        ebikes.findByIdForUpdate(ebikeId).ifPresent(EBike::restoreToService);
    }

    /**
     * SCRUM-1130 (US7.13): the operator takes a docked e-bike to another station with a free dock
     * (BR3), and the move is recorded.
     */
    @Transactional
    public EBikeMove move(String code, long toStationId, long operatorId) {
        EBike bike = lock(code);
        Station to = lockWithRoom(toStationId);
        Station from = bike.moveTo(to);
        return moves.save(new EBikeMove(bike, from, to, clock.instant(), operatorId));
    }

    /** SCRUM-1130: the latest moves, newest first. */
    @Transactional(readOnly = true)
    public List<EBikeMove> recentMoves() {
        return moves.findTop20ByOrderByMovedAtDescIdDesc();
    }

    private EBike lock(String code) {
        return ebikes.findByCodeForUpdate(code).orElseThrow(() -> new EBikeNotFoundException(code));
    }

    private static BikeRef ref(EBike bike, Station station) {
        return new BikeRef(bike.getId(), bike.getCode(), bike.getType(), station == null ? null : station.getId());
    }

    /**
     * US7.9: telemetry keeps the fleet state in line with reality. Unknown codes are ignored. Locks the
     * row like every other change: saving the bike writes all its columns, so a reading taken from an
     * old copy would undo a reservation or a use that ended meanwhile.
     */
    @Transactional
    public boolean applyTelemetry(String code, int battery, Double lat, Double lon, Boolean locked, Instant at) {
        Optional<EBike> bike = ebikes.findByCodeForUpdate(code);
        if (bike.isEmpty()) {
            log.warn("Telemetry for unknown e-bike {}", code);
            return false;
        }
        bike.get().applyTelemetry(battery, lat, lon, locked, at);
        return true;
    }
}
