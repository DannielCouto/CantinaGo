package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.domain.EBike;
import pt.ua.cantinago.fleet.domain.EBikeStatus;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.fleet.domain.Station;
import pt.ua.cantinago.rentals.RentalService;
import pt.ua.cantinago.rentals.domain.Rental;

/** SCRUM-49: the bike's battery and position for BR18. */
class RentalCourierBikesTest {

    private static final long TIAGO = 6L;
    private static final Instant T = Instant.parse("2026-11-24T12:00:00Z");

    private final RentalService rentals = mock(RentalService.class);
    private final FleetService fleet = mock(FleetService.class);
    private final RentalCourierBikes adapter = new RentalCourierBikes(rentals, fleet);
    private final Station crasto = new Station("Crasto", 40.6237, -8.6575, 10);
    private final EBike bike = new EBike("EB-07", EBikeType.CARGO, EBikeStatus.IN_USE, 64, null);

    private void riding() {
        when(rentals.findActiveRental(TIAGO)).thenReturn(Optional.of(new Rental(TIAGO, 7L, "EB-07", 3L, T, 120)));
        when(fleet.findEBike(7L)).thenReturn(Optional.of(bike));
        when(fleet.findStation(3L)).thenReturn(Optional.of(crasto));
    }

    @Test
    void usesTheLastTelemetryPosition() {
        riding();
        bike.applyTelemetry(58, 40.6300, -8.6580, false, T);

        assertThat(adapter.bikeInUse(TIAGO)).contains(new CourierBikes.BikeInUse(EBikeType.CARGO, 58, 40.6300, -8.6580, T));
    }

    @Test
    void withoutTelemetryTheBikeIsWhereTheUseStarted() {
        riding();

        assertThat(adapter.bikeInUse(TIAGO)).contains(new CourierBikes.BikeInUse(EBikeType.CARGO, 64, 40.6237, -8.6575, T));
    }

    /** Review fix: a position reported before this use started is stale; the bike was docked since. */
    @Test
    void aPositionFromBeforeTheUseIsIgnored() {
        riding();
        bike.applyTelemetry(58, 40.6400, -8.6400, false, T.minusSeconds(86_400));

        assertThat(adapter.bikeInUse(TIAGO)).contains(new CourierBikes.BikeInUse(EBikeType.CARGO, 58, 40.6237, -8.6575, T));
    }

    @Test
    void noRentalNoBike() {
        when(rentals.findActiveRental(TIAGO)).thenReturn(Optional.empty());

        assertThat(adapter.bikeInUse(TIAGO)).isEmpty();
    }
}
