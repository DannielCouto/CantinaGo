package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.orders.domain.Geo;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderStatus;

/** SCRUM-39 (US3.6): the customer's order says when its courier is about to arrive. */
class ArrivalServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-24T13:00:00Z");

    private final CourierBikes bikes = mock(CourierBikes.class);
    private final ArrivalService arrival = new ArrivalService(bikes, Clock.fixed(NOW, ZoneOffset.UTC));

    /** The fixture delivers to 40.63, -8.65. */
    private static Order carriedBy(long courier, OrderStatus status) {
        Order o = OrderFixtures.order(status);
        ReflectionTestUtils.setField(o, "courierId", courier);
        ReflectionTestUtils.setField(o, "pickedUpAt", NOW.minusSeconds(60));
        return o;
    }

    private void bikeAt(long courier, double kmNorthOfTheDoor, Instant seenAt) {
        double[] p = Geo.pointAtDistanceNorth(40.63, -8.65, kmNorthOfTheDoor);
        when(bikes.bikeInUse(courier))
                .thenReturn(Optional.of(new CourierBikes.BikeInUse(EBikeType.NORMAL, 80, p[0], p[1], seenAt)));
    }

    @Test
    void aPickedUpOrderWhoseCourierIsNearIsArriving() {
        bikeAt(6L, 0.25, NOW);

        assertThat(arrival.isArriving(carriedBy(6L, OrderStatus.PICKED_UP))).isTrue();
    }

    /**
     * Only a position reported since the pickup: before it (or the station where the use started) the
     * courier was not yet bringing this order.
     */
    @Test
    void aPositionFromBeforeThePickupDoesNotCount() {
        bikeAt(6L, 0.05, NOW.minusSeconds(61));

        assertThat(arrival.isArriving(carriedBy(6L, OrderStatus.PICKED_UP))).isFalse();
    }

    @Test
    void aPositionFromThePickupOnCounts() {
        bikeAt(6L, 0.05, NOW.minusSeconds(60));

        assertThat(arrival.isArriving(carriedBy(6L, OrderStatus.PICKED_UP))).isTrue();
    }

    @Test
    void aCourierStillFarIsNotArriving() {
        bikeAt(6L, 0.8, NOW);

        assertThat(arrival.isArriving(carriedBy(6L, OrderStatus.PICKED_UP))).isFalse();
    }

    /** Near the door but before the pickup: the courier may be coming to the counter, not to the customer. */
    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "PICKED_UP", mode = EnumSource.Mode.EXCLUDE)
    void onlyOnTheWayToTheCustomer(OrderStatus status) {
        bikeAt(6L, 0.0, NOW);

        assertThat(arrival.isArriving(carriedBy(6L, status))).isFalse();
    }

    @Test
    void aCourierWithoutAnEBikeInUseIsNotArriving() {
        when(bikes.bikeInUse(6L)).thenReturn(Optional.empty());

        assertThat(arrival.isArriving(carriedBy(6L, OrderStatus.PICKED_UP))).isFalse();
    }

    @Test
    void anEBikeWithoutAPositionIsNotArriving() {
        when(bikes.bikeInUse(6L))
                .thenReturn(Optional.of(new CourierBikes.BikeInUse(EBikeType.NORMAL, 80, null, null, null)));

        assertThat(arrival.isArriving(carriedBy(6L, OrderStatus.PICKED_UP))).isFalse();
    }

    @Test
    void anOrderNotYetPickedUpDoesNotLookUpAnyBike() {
        arrival.isArriving(OrderFixtures.order(OrderStatus.PAID));

        verifyNoInteractions(bikes);
    }
}
