package pt.ua.cantinago.rentals;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;
import pt.ua.cantinago.fleet.BikeRef;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.RentalRepository;
import pt.ua.cantinago.rentals.domain.Reservation;
import pt.ua.cantinago.rentals.domain.ReservationRepository;
import pt.ua.cantinago.rentals.domain.ReservationStatus;

/** Reservations and rentals of e-bikes by couriers (US7.1; BR2, BR6, BR7). */
@Service
public class RentalService {

    private final ReservationRepository reservations;
    private final RentalRepository rentals;
    private final FleetService fleet;
    private final UsageRulesService rules;
    private final Clock clock;

    public RentalService(ReservationRepository reservations, RentalRepository rentals, FleetService fleet,
            UsageRulesService rules, Clock clock) {
        this.reservations = reservations;
        this.rentals = rentals;
        this.fleet = fleet;
        this.rules = rules;
        this.clock = clock;
    }

    @Transactional
    public Reservation reserve(long courierId, String ebikeCode) {
        Instant now = clock.instant();
        if (activeReservation(courierId, now).isPresent()) {
            throw new CourierBusyException("You already have an active reservation");
        }
        if (rentals.findActiveByCourierId(courierId).isPresent()) {
            throw new CourierBusyException("You already have an e-bike in use");
        }
        BikeRef bike = fleet.reserve(ebikeCode);
        Duration window = Duration.ofMinutes(rules.current().reservationMinutes());
        return reservations.save(new Reservation(courierId, bike.id(), bike.code(), now, window));
    }

    @Transactional
    public void cancelReservation(long courierId, long reservationId) {
        Reservation r = reservations.findById(reservationId)
                .filter(found -> found.getCourierId() == courierId)
                .filter(found -> found.getStatus() == ReservationStatus.ACTIVE)
                .orElseThrow(() -> new ReservationNotFoundException(reservationId));
        r.cancel();
        fleet.releaseReservation(r.getEbikeId());
    }

    /** BR6: run on a schedule; reservations past their window free their bikes. */
    @Transactional
    public int expireReservations() {
        List<Reservation> due =
                reservations.findByStatusAndExpiresAtLessThanEqual(ReservationStatus.ACTIVE, clock.instant());
        due.forEach(this::expire);
        return due.size();
    }

    @Transactional
    public Rental unlock(long courierId, String ebikeCode) {
        Instant now = clock.instant();
        if (rentals.findActiveByCourierId(courierId).isPresent()) {
            throw new CourierBusyException("You already have an e-bike in use");
        }
        Optional<Reservation> reservation = activeReservation(courierId, now);
        if (reservation.isPresent() && !reservation.get().getEbikeCode().equals(ebikeCode)) {
            throw new CourierBusyException(
                    "You have e-bike " + reservation.get().getEbikeCode() + " reserved; cancel it first");
        }
        BikeRef bike = fleet.unlock(ebikeCode, reservation.isPresent());
        reservation.ifPresent(Reservation::convert);
        UsageRules current = rules.current();
        return rentals.save(
                new Rental(courierId, bike.id(), bike.code(), bike.stationId(), now, current.maxRentalMinutes()));
    }

    @Transactional(readOnly = true)
    public Optional<Reservation> findActiveReservation(long courierId) {
        return reservations.findByCourierIdAndStatus(courierId, ReservationStatus.ACTIVE)
                .filter(r -> !r.isExpiredAt(clock.instant()));
    }

    @Transactional(readOnly = true)
    public Optional<Rental> findActiveRental(long courierId) {
        return rentals.findActiveByCourierId(courierId);
    }

    @Transactional(readOnly = true)
    public List<Rental> history(long courierId) {
        return rentals.findByCourierIdOrderByStartedAtDesc(courierId);
    }

    /** The courier's active reservation, expiring it first if its window has passed (BR6). */
    private Optional<Reservation> activeReservation(long courierId, Instant now) {
        Optional<Reservation> r = reservations.findByCourierIdAndStatus(courierId, ReservationStatus.ACTIVE);
        if (r.isPresent() && r.get().isExpiredAt(now)) {
            expire(r.get());
            return Optional.empty();
        }
        return r;
    }

    private void expire(Reservation r) {
        r.expire();
        fleet.releaseReservation(r.getEbikeId());
    }
}
