package pt.ua.cantinago.rentals;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;
import pt.ua.cantinago.fleet.BikeRef;
import pt.ua.cantinago.fleet.EBikeWithdrawnEvent;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.maintenance.MaintenanceService;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.TicketSource;
import pt.ua.cantinago.payments.PaymentService;
import pt.ua.cantinago.rentals.domain.Overtime;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.RentalRepository;
import pt.ua.cantinago.rentals.domain.RentalStatus;
import pt.ua.cantinago.rentals.domain.Reservation;
import pt.ua.cantinago.rentals.domain.ReservationRepository;
import pt.ua.cantinago.rentals.domain.ReservationStatus;

/** Reservations and rentals of e-bikes by couriers (US7.1, US7.5, US7.6; BR2–BR7). */
@Service
public class RentalService {

    static final int FREE_CANCEL_MINUTES = 5;
    private static final Duration FREE_CANCEL = Duration.ofMinutes(FREE_CANCEL_MINUTES);

    private final ReservationRepository reservations;
    private final RentalRepository rentals;
    private final FleetService fleet;
    private final UsageRulesService rules;
    private final PaymentService payments;
    private final MaintenanceService maintenance;
    private final Clock clock;

    public RentalService(ReservationRepository reservations, RentalRepository rentals, FleetService fleet,
            UsageRulesService rules, PaymentService payments, MaintenanceService maintenance, Clock clock) {
        this.reservations = reservations;
        this.rentals = rentals;
        this.fleet = fleet;
        this.rules = rules;
        this.payments = payments;
        this.maintenance = maintenance;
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
        Rental rental = rentals.save(
                new Rental(courierId, bike.id(), bike.code(), bike.stationId(), now, current.maxRentalMinutes()));
        // BR4: last, so a declined deposit rolls the whole unlock back.
        payments.chargeDeposit(rental.getId(), current.deposit());
        return rental;
    }

    /**
     * US7.5: ends the use at a station with a free dock (BR3), charges overtime over the limit the
     * rental started with (BR2, BR5) and refunds the deposit (BR4; damage reports come with US7.2).
     */
    @Transactional
    public Rental returnBike(long courierId, long rentalId, long stationId) {
        Rental rental = activeRental(courierId, rentalId);
        endAt(rental, stationId, clock.instant());
        payments.refundDeposit(rental.getId());
        return rental;
    }

    private Rental activeRental(long courierId, long rentalId) {
        return rentals.findById(rentalId)
                .filter(r -> r.getCourierId() == courierId && r.getStatus() == RentalStatus.ACTIVE)
                .orElseThrow(() -> new RentalNotFoundException(rentalId));
    }

    /** BR3 return at the station, then BR5 overtime over the rental's own limit (BR2). */
    private void endAt(Rental rental, long stationId, Instant now) {
        fleet.returnBike(rental.getEbikeId(), stationId);
        rental.end(stationId, now);
        UsageRules current = rules.current();
        BigDecimal overtime = Overtime.charge(Duration.between(rental.getStartedAt(), now),
                rental.getMaxRentalMinutes(), current.overtimeBlockMinutes(), current.overtimeBlockPrice());
        payments.chargeOvertime(rental.getId(), overtime);
    }

    /**
     * US7.2: the courier reports a fault during the use. In the first {@value #FREE_CANCEL_MINUTES}
     * minutes the use is cancelled at no cost and the bike goes back to its start station; later,
     * the use ends at the station given, as a normal return. Either way a ticket is opened and the
     * deposit is refunded (a fault report is not damage caused by the courier).
     */
    @Transactional
    public Rental reportFault(long courierId, long rentalId, String description, Long stationId) {
        Rental rental = activeRental(courierId, rentalId);
        Instant now = clock.instant();
        boolean early = Duration.between(rental.getStartedAt(), now).compareTo(FREE_CANCEL) < 0;
        if (early) {
            fleet.returnBike(rental.getEbikeId(), rental.getStartStationId());
            rental.cancel(now);
        } else {
            if (stationId == null) {
                throw new IllegalArgumentException("Say at which station you left the e-bike");
            }
            endAt(rental, stationId, now);
        }
        maintenance.report(rental.getEbikeCode(), Severity.ofFault(description), description, TicketSource.COURIER);
        payments.refundDeposit(rental.getId());
        return rental;
    }

    /** A reserved bike went to maintenance: its reservation is cancelled. */
    @EventListener
    public void onBikeWithdrawn(EBikeWithdrawnEvent event) {
        reservations.findByEbikeIdAndStatus(event.ebikeId(), ReservationStatus.ACTIVE).ifPresent(Reservation::cancel);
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
