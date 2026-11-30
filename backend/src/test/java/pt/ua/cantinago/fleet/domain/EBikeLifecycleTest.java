package pt.ua.cantinago.fleet.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** Transitions of the e-bike lifecycle (Product Specs, 3.3) used by reservations and rentals. */
class EBikeLifecycleTest {

    private static final int MIN = 20;
    private final Station deti = new Station("DETI", 40.63, -8.66, 10);

    private EBike bike(EBikeStatus status, int battery) {
        return new EBike("EB-07", EBikeType.NORMAL, status, battery, deti);
    }

    @ParameterizedTest(name = "reserve {0} with {1}% -> accepted={2}")
    @CsvSource({
        "AVAILABLE,   20, true",
        "AVAILABLE,   19, false",
        "RESERVED,    90, false",
        "IN_USE,      90, false",
        "MAINTENANCE, 90, false",
        "RETIRED,     90, false"
    })
    void br1ReserveOnlyWhenReservable(EBikeStatus status, int battery, boolean accepted) {
        EBike bike = bike(status, battery);

        if (accepted) {
            bike.reserve(MIN);
            assertThat(bike.getStatus()).isEqualTo(EBikeStatus.RESERVED);
        } else {
            assertThatThrownBy(() -> bike.reserve(MIN)).isInstanceOf(EBikeNotAvailableException.class);
            assertThat(bike.getStatus()).isEqualTo(status);
        }
    }

    @Test
    void br6ReleasingAReservationMakesTheBikeAvailable() {
        EBike bike = bike(EBikeStatus.RESERVED, 80);

        bike.releaseReservation();

        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.AVAILABLE);
    }

    @Test
    void releasingDoesNotTouchABikeThatIsNoLongerReserved() {
        EBike bike = bike(EBikeStatus.MAINTENANCE, 80);

        bike.releaseReservation();

        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.MAINTENANCE);
    }

    @ParameterizedTest(name = "unlock available with {0}% -> accepted={1}")
    @CsvSource({"20, true", "19, false"})
    void br1UnlockWithoutReservationNeedsMinimumBattery(int battery, boolean accepted) {
        EBike bike = bike(EBikeStatus.AVAILABLE, battery);

        if (accepted) {
            bike.unlock(MIN, false);
            assertThat(bike.getStatus()).isEqualTo(EBikeStatus.IN_USE);
        } else {
            assertThatThrownBy(() -> bike.unlock(MIN, false)).isInstanceOf(EBikeNotAvailableException.class);
        }
    }

    @Test
    void unlockingTheReservedBikeStartsTheUse() {
        EBike bike = bike(EBikeStatus.RESERVED, 80);

        bike.unlock(MIN, true);

        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.IN_USE);
        assertThat(bike.isLocked()).isFalse();
        assertThat(bike.getStation()).isNull();
    }

    @Test
    void aReservedBikeCannotBeUnlockedByAnotherCourier() {
        EBike bike = bike(EBikeStatus.RESERVED, 80);

        assertThatThrownBy(() -> bike.unlock(MIN, false)).isInstanceOf(EBikeNotAvailableException.class);
        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.RESERVED);
    }

    @ParameterizedTest
    @EnumSource(value = EBikeStatus.class, names = {"IN_USE", "MAINTENANCE", "RETIRED"})
    void bikesOutOfServiceCannotBeUnlocked(EBikeStatus status) {
        EBike bike = bike(status, 90);

        assertThatThrownBy(() -> bike.unlock(MIN, true)).isInstanceOf(EBikeNotAvailableException.class);
        assertThatThrownBy(() -> bike.unlock(MIN, false)).isInstanceOf(EBikeNotAvailableException.class);
    }

    @Test
    void returningPutsTheBikeBackAtTheStation() {
        EBike bike = bike(EBikeStatus.RESERVED, 80);
        bike.unlock(MIN, true);
        Station biblioteca = new Station("Biblioteca", 40.63, -8.66, 10);

        bike.returnTo(biblioteca);

        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.AVAILABLE);
        assertThat(bike.getStation()).isSameAs(biblioteca);
        assertThat(bike.isLocked()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = EBikeStatus.class, names = {"AVAILABLE", "RESERVED", "MAINTENANCE", "RETIRED"})
    void onlyABikeInUseCanBeReturned(EBikeStatus status) {
        EBike bike = bike(status, 80);

        assertThatThrownBy(() -> bike.returnTo(deti)).isInstanceOf(EBikeNotAvailableException.class);
    }

    @ParameterizedTest
    @EnumSource(value = EBikeStatus.class, names = {"AVAILABLE", "RESERVED"})
    void withdrawingADockedBikeSendsItToMaintenance(EBikeStatus status) {
        EBike bike = bike(status, 80);

        assertThat(bike.withdrawForMaintenance()).isTrue();
        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.MAINTENANCE);
    }

    /** A bike in use cannot be taken from the courier: it goes to maintenance when it is returned. */
    @Test
    void withdrawingABikeInUseWaitsForTheReturn() {
        EBike bike = bike(EBikeStatus.RESERVED, 80);
        bike.unlock(MIN, true);

        assertThat(bike.withdrawForMaintenance()).isFalse();
        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.IN_USE);

        bike.returnTo(deti);
        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.MAINTENANCE);
        assertThat(bike.getStation()).isSameAs(deti);
    }

    @Test
    void withdrawingABikeAlreadyInMaintenanceChangesNothing() {
        EBike bike = bike(EBikeStatus.MAINTENANCE, 80);

        assertThat(bike.withdrawForMaintenance()).isFalse();
        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.MAINTENANCE);
    }

    @Test
    void aRetiredBikeCannotGoToMaintenance() {
        assertThatThrownBy(() -> bike(EBikeStatus.RETIRED, 80).withdrawForMaintenance())
                .isInstanceOf(EBikeNotAvailableException.class);
    }

    @Test
    void closingTheTicketPutsTheBikeBackInService() {
        EBike bike = bike(EBikeStatus.MAINTENANCE, 80);

        bike.restoreToService();

        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.AVAILABLE);
    }

    @ParameterizedTest
    @EnumSource(value = EBikeStatus.class, names = {"AVAILABLE", "RESERVED", "IN_USE", "RETIRED"})
    void onlyABikeInMaintenanceIsRestored(EBikeStatus status) {
        EBike bike = bike(status, 80);

        bike.restoreToService();

        assertThat(bike.getStatus()).isEqualTo(status);
    }

    /** US7.8: the operator deactivates a docked bike; never one in use. */
    @ParameterizedTest(name = "deactivate {0} -> {1}")
    @CsvSource({"AVAILABLE, MAINTENANCE", "RESERVED, MAINTENANCE", "MAINTENANCE, MAINTENANCE"})
    void deactivateSendsToMaintenance(EBikeStatus from, EBikeStatus to) {
        EBike bike = bike(from, 80);

        bike.deactivate();

        assertThat(bike.getStatus()).isEqualTo(to);
    }

    @ParameterizedTest
    @EnumSource(value = EBikeStatus.class, names = {"IN_USE", "RETIRED"})
    void cannotDeactivateABikeInUseOrRetired(EBikeStatus status) {
        EBike bike = bike(status, 80);

        assertThatThrownBy(bike::deactivate).isInstanceOf(EBikeNotAvailableException.class);
        assertThat(bike.getStatus()).isEqualTo(status);
    }

    @Test
    void activateReturnsABikeInMaintenanceToService() {
        EBike bike = bike(EBikeStatus.MAINTENANCE, 80);

        bike.activate();

        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.AVAILABLE);
    }

    @ParameterizedTest
    @EnumSource(value = EBikeStatus.class, names = {"AVAILABLE", "RESERVED", "IN_USE", "RETIRED"})
    void onlyABikeInMaintenanceCanBeActivated(EBikeStatus status) {
        assertThatThrownBy(() -> bike(status, 80).activate()).isInstanceOf(EBikeNotAvailableException.class);
    }

    /** US7.8, lifecycle 3.3: any state except in use can be retired; it is final and frees the dock. */
    @ParameterizedTest
    @EnumSource(value = EBikeStatus.class, names = {"AVAILABLE", "RESERVED", "MAINTENANCE"})
    void retireIsFinalAndFreesTheDock(EBikeStatus status) {
        EBike bike = bike(status, 80);

        bike.retire();

        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.RETIRED);
        assertThat(bike.getStation()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = EBikeStatus.class, names = {"IN_USE", "RETIRED"})
    void cannotRetireABikeInUseOrAlreadyRetired(EBikeStatus status) {
        assertThatThrownBy(() -> bike(status, 80).retire()).isInstanceOf(EBikeNotAvailableException.class);
    }
}

