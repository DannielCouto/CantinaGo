package pt.ua.cantinago.rentals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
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
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;
import pt.ua.cantinago.fleet.BikeRef;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.RentalRepository;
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
    private RentalService service;

    @BeforeEach
    void setUp() {
        service = new RentalService(reservations, rentals, fleet, rules, Clock.fixed(NOW, ZoneOffset.UTC));
        when(rules.current()).thenReturn(
                new UsageRules(120, 20, 15, new BigDecimal("10.00"), 15, new BigDecimal("0.50"), true));
        when(reservations.findByCourierIdAndStatus(TIAGO, ReservationStatus.ACTIVE)).thenReturn(Optional.empty());
        when(rentals.findActiveByCourierId(TIAGO)).thenReturn(Optional.empty());
        when(reservations.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(rentals.save(any())).thenAnswer(inv -> inv.getArgument(0));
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

    private static Rental activeRental(String code) {
        return new Rental(TIAGO, 7L, code, 3L, NOW.minus(Duration.ofMinutes(10)), 120);
    }
}
