package pt.ua.cantinago.rentals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;
import pt.ua.cantinago.fleet.BikeRef;
import pt.ua.cantinago.fleet.EBikeWithdrawnEvent;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.StationFullException;
import pt.ua.cantinago.maintenance.MaintenanceService;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.TicketSource;
import pt.ua.cantinago.payments.PaymentService;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.RentalRepository;
import pt.ua.cantinago.rentals.domain.RentalStatus;
import pt.ua.cantinago.rentals.domain.Reservation;
import pt.ua.cantinago.rentals.domain.ReservationRepository;
import pt.ua.cantinago.rentals.domain.ReservationStatus;

class RentalServiceTest {

    private static final long TIAGO = 6L;
    private static final Instant NOW = Instant.parse("2026-11-24T12:00:00Z");
    private static final BikeRef EB07 = new BikeRef(7L, "EB-07", EBikeType.NORMAL, 3L);

    private final ReservationRepository reservations = mock(ReservationRepository.class);
    private final RentalRepository rentals = mock(RentalRepository.class);
    private final FleetService fleet = mock(FleetService.class);
    private final UsageRulesService rules = mock(UsageRulesService.class);
    private final PaymentService payments = mock(PaymentService.class);
    private final MaintenanceService maintenance = mock(MaintenanceService.class);
    private final MutableClock clock = new MutableClock(NOW);
    private RentalService service;

    @BeforeEach
    void setUp() {
        service = new RentalService(reservations, rentals, fleet, rules, payments, maintenance, clock);
        when(rules.current()).thenReturn(
                new UsageRules(120, 20, 15, new BigDecimal("10.00"), 15, new BigDecimal("0.50"), true, 24, 4));
        when(reservations.findByCourierIdAndStatus(TIAGO, ReservationStatus.ACTIVE)).thenReturn(Optional.empty());
        when(rentals.findActiveByCourierId(TIAGO)).thenReturn(Optional.empty());
        when(reservations.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(rentals.save(any())).thenAnswer(inv -> {
            Rental r = inv.getArgument(0);
            if (r.getId() == null) {
                ReflectionTestUtils.setField(r, "id", 21L);
            }
            return r;
        });
    }

    @Test
    void reserveHoldsTheBikeForTheReservationWindow() {
        when(fleet.reserve("EB-07")).thenReturn(EB07);

        Reservation r = service.reserve(TIAGO, "EB-07");

        assertThat(r.getEbikeCode()).isEqualTo("EB-07");
        assertThat(r.getStatus()).isEqualTo(ReservationStatus.ACTIVE);
        assertThat(r.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
    }

    @Test
    void br7SecondReservationIsRefused() {
        when(reservations.findByCourierIdAndStatus(TIAGO, ReservationStatus.ACTIVE))
                .thenReturn(Optional.of(new Reservation(TIAGO, 8L, "EB-08", NOW, Duration.ofMinutes(15))));

        assertThatThrownBy(() -> service.reserve(TIAGO, "EB-07")).isInstanceOf(CourierBusyException.class);
        verify(fleet, never()).reserve(anyString());
    }

    @Test
    void br7CannotReserveDuringARental() {
        when(rentals.findActiveByCourierId(TIAGO)).thenReturn(Optional.of(activeRental("EB-08")));

        assertThatThrownBy(() -> service.reserve(TIAGO, "EB-07")).isInstanceOf(CourierBusyException.class);
        verify(fleet, never()).reserve(anyString());
    }

    @Test
    void anExpiredReservationDoesNotBlockANewOne() {
        Reservation old = new Reservation(TIAGO, 8L, "EB-08", NOW.minus(Duration.ofMinutes(15)), Duration.ofMinutes(15));
        when(reservations.findByCourierIdAndStatus(TIAGO, ReservationStatus.ACTIVE)).thenReturn(Optional.of(old));
        when(fleet.reserve("EB-07")).thenReturn(EB07);

        service.reserve(TIAGO, "EB-07");

        assertThat(old.getStatus()).isEqualTo(ReservationStatus.EXPIRED);
        verify(fleet).releaseReservation(8L);
    }

    @Test
    void cancelReleasesTheBike() {
        Reservation r = new Reservation(TIAGO, 7L, "EB-07", NOW, Duration.ofMinutes(15));
        when(reservations.findById(1L)).thenReturn(Optional.of(r));

        service.cancelReservation(TIAGO, 1L);

        assertThat(r.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        verify(fleet).releaseReservation(7L);
    }

    @Test
    void cannotCancelAnotherCouriersReservation() {
        when(reservations.findById(1L)).thenReturn(Optional.of(new Reservation(99L, 7L, "EB-07", NOW, Duration.ofMinutes(15))));

        assertThatThrownBy(() -> service.cancelReservation(TIAGO, 1L)).isInstanceOf(ReservationNotFoundException.class);
        verify(fleet, never()).releaseReservation(7L);
    }

    @Test
    void br6ExpireReleasesTheBikesOfDueReservations() {
        Reservation due = new Reservation(TIAGO, 7L, "EB-07", NOW.minus(Duration.ofMinutes(15)), Duration.ofMinutes(15));
        when(reservations.findByStatusAndExpiresAtLessThanEqual(ReservationStatus.ACTIVE, NOW)).thenReturn(List.of(due));

        int expired = service.expireReservations();

        assertThat(expired).isEqualTo(1);
        assertThat(due.getStatus()).isEqualTo(ReservationStatus.EXPIRED);
        verify(fleet).releaseReservation(7L);
    }

    @Test
    void unlockingTheReservedBikeConvertsTheReservation() {
        Reservation r = new Reservation(TIAGO, 7L, "EB-07", NOW.minus(Duration.ofMinutes(5)), Duration.ofMinutes(15));
        when(reservations.findByCourierIdAndStatus(TIAGO, ReservationStatus.ACTIVE)).thenReturn(Optional.of(r));
        when(fleet.unlock("EB-07", true)).thenReturn(EB07);

        Rental rental = service.unlock(TIAGO, "EB-07");

        assertThat(r.getStatus()).isEqualTo(ReservationStatus.CONVERTED);
        assertThat(rental.getStartStationId()).isEqualTo(3L);
        assertThat(rental.getStartedAt()).isEqualTo(NOW);
    }

    /** BR2: the rental keeps the maximum duration in force when it started. */
    @Test
    void br2RentalKeepsTheMaximumDurationOfItsStart() {
        when(fleet.unlock("EB-07", false)).thenReturn(EB07);

        Rental rental = service.unlock(TIAGO, "EB-07");

        assertThat(rental.getMaxRentalMinutes()).isEqualTo(120);
    }

    @Test
    void unlockWithoutReservationUsesTheFreeBike() {
        when(fleet.unlock("EB-07", false)).thenReturn(EB07);

        service.unlock(TIAGO, "EB-07");

        verify(fleet).unlock("EB-07", false);
    }

    @Test
    void unlockAfterTheReservationExpiredTreatsTheBikeAsFree() {
        Reservation r = new Reservation(TIAGO, 7L, "EB-07", NOW.minus(Duration.ofMinutes(15)), Duration.ofMinutes(15));
        when(reservations.findByCourierIdAndStatus(TIAGO, ReservationStatus.ACTIVE)).thenReturn(Optional.of(r));
        when(fleet.unlock("EB-07", false)).thenReturn(EB07);

        service.unlock(TIAGO, "EB-07");

        assertThat(r.getStatus()).isEqualTo(ReservationStatus.EXPIRED);
        verify(fleet).releaseReservation(7L);
        verify(fleet).unlock("EB-07", false);
    }

    @Test
    void cannotUnlockAnotherBikeWhileHoldingAReservation() {
        Reservation r = new Reservation(TIAGO, 8L, "EB-08", NOW, Duration.ofMinutes(15));
        when(reservations.findByCourierIdAndStatus(TIAGO, ReservationStatus.ACTIVE)).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> service.unlock(TIAGO, "EB-07")).isInstanceOf(CourierBusyException.class);
        verify(fleet, never()).unlock(anyString(), anyBoolean());
    }

    @Test
    void br7OnlyOneActiveRental() {
        when(rentals.findActiveByCourierId(TIAGO)).thenReturn(Optional.of(activeRental("EB-07")));

        assertThatThrownBy(() -> service.unlock(TIAGO, "EB-08")).isInstanceOf(CourierBusyException.class);
        verify(fleet, never()).unlock(anyString(), anyBoolean());
    }

    /** BR4: the deposit is charged when the use starts. */
    @Test
    void br4UnlockChargesTheDeposit() {
        when(fleet.unlock("EB-07", false)).thenReturn(EB07);

        service.unlock(TIAGO, "EB-07");

        verify(payments).chargeDeposit(21L, new BigDecimal("10.00"));
    }

    @Test
    void returnEndsTheRentalAtTheStation() {
        Rental rental = startedRental();
        clock.advance(Duration.ofMinutes(40));

        Rental ended = service.returnBike(TIAGO, 21L, 2L);

        assertThat(ended.getStatus()).isEqualTo(RentalStatus.ENDED);
        assertThat(ended.getEndStationId()).isEqualTo(2L);
        assertThat(ended.getEndedAt()).isEqualTo(NOW.plus(Duration.ofMinutes(40)));
        verify(fleet).returnBike(7L, 2L);
        assertThat(rental).isSameAs(ended);
    }

    @Test
    void br4ReturnRefundsTheDeposit() {
        startedRental();
        clock.advance(Duration.ofMinutes(40));

        service.returnBike(TIAGO, 21L, 2L);

        verify(payments).refundDeposit(21L);
    }

    /** C7: returned after 140 minutes with a 120-minute limit, two blocks of overtime (1.00 EUR). */
    @Test
    void br5ReturnChargesOvertime() {
        startedRental();
        clock.advance(Duration.ofMinutes(140));

        service.returnBike(TIAGO, 21L, 2L);

        verify(payments).chargeOvertime(21L, new BigDecimal("1.00"));
    }

    /** BR2: the limit of the rental's start applies, even if the rules changed since. */
    @Test
    void br2OvertimeUsesTheLimitOfTheRentalStart() {
        startedRental();
        when(rules.current()).thenReturn(
                new UsageRules(150, 20, 15, new BigDecimal("10.00"), 15, new BigDecimal("0.50"), true, 24, 4));
        clock.advance(Duration.ofMinutes(140));

        service.returnBike(TIAGO, 21L, 2L);

        verify(payments).chargeOvertime(21L, new BigDecimal("1.00"));
    }

    @Test
    void returnToAFullStationKeepsTheRentalActive() {
        Rental rental = startedRental();
        doThrow(new StationFullException("Biblioteca")).when(fleet).returnBike(7L, 2L);

        assertThatThrownBy(() -> service.returnBike(TIAGO, 21L, 2L)).isInstanceOf(StationFullException.class);
        assertThat(rental.getStatus()).isEqualTo(RentalStatus.ACTIVE);
        verify(payments, never()).refundDeposit(anyLong());
    }

    @Test
    void cannotReturnAnotherCouriersRental() {
        Rental other = new Rental(99L, 7L, "EB-07", 3L, NOW, 120);
        when(rentals.findById(21L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.returnBike(TIAGO, 21L, 2L)).isInstanceOf(RentalNotFoundException.class);
        verify(fleet, never()).returnBike(anyLong(), anyLong());
    }

    /** US7.2: within 5 minutes the use is cancelled at no cost and the bike goes back to its station. */
    @Test
    void faultInTheFirstMinutesCancelsTheUse() {
        Rental rental = startedRental();
        clock.advance(Duration.ofMinutes(4).plusSeconds(59));

        Rental after = service.reportFault(TIAGO, 21L, "pedal partido", null);

        assertThat(after.getStatus()).isEqualTo(RentalStatus.CANCELLED);
        assertThat(after.getEndStationId()).isEqualTo(3L);
        verify(fleet).returnBike(7L, 3L);
        verify(maintenance).report("EB-07", Severity.NORMAL, "pedal partido", TicketSource.COURIER);
        verify(payments).refundDeposit(21L);
        verify(payments, never()).chargeOvertime(anyLong(), any());
        assertThat(rental).isSameAs(after);
    }

    @Test
    void faultAfterFiveMinutesEndsTheUseAtTheStationGiven() {
        startedRental();
        clock.advance(Duration.ofMinutes(5));

        Rental after = service.reportFault(TIAGO, 21L, "travões", 2L);

        assertThat(after.getStatus()).isEqualTo(RentalStatus.ENDED);
        verify(fleet).returnBike(7L, 2L);
        verify(maintenance).report("EB-07", Severity.CRITICAL, "travões", TicketSource.COURIER);
        verify(payments).refundDeposit(21L);
    }

    @Test
    void faultAfterFiveMinutesNeedsAStation() {
        startedRental();
        clock.advance(Duration.ofMinutes(10));

        assertThatThrownBy(() -> service.reportFault(TIAGO, 21L, "travões", null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(maintenance, never()).report(anyString(), any(), anyString(), any());
    }

    /** A reserved bike that goes to maintenance loses its reservation. */
    @Test
    void reservationOfAWithdrawnBikeIsCancelled() {
        Reservation r = new Reservation(TIAGO, 7L, "EB-07", NOW, Duration.ofMinutes(15));
        when(reservations.findByEbikeIdAndStatus(7L, ReservationStatus.ACTIVE)).thenReturn(Optional.of(r));

        service.onBikeWithdrawn(new EBikeWithdrawnEvent(7L, "EB-07"));

        assertThat(r.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    private Rental startedRental() {
        Rental rental = new Rental(TIAGO, 7L, "EB-07", 3L, NOW, 120);
        ReflectionTestUtils.setField(rental, "id", 21L);
        when(rentals.findById(21L)).thenReturn(Optional.of(rental));
        return rental;
    }

    /** A clock the tests move forward. */
    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            now = start;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static Rental activeRental(String code) {
        return new Rental(TIAGO, 7L, code, 3L, NOW.minus(Duration.ofMinutes(10)), 120);
    }
}
