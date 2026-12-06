package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;
import org.junit.jupiter.api.Test;

/** SCRUM-50: the manager takes an order back from a courier before pickup, so another one delivers it. */
class OrderReleaseTest {

    private static final long TIAGO = 6L;

    private static Order assigned() {
        Order o = OrderFixtures.order(OrderStatus.READY);
        o.assign(TIAGO, OrderFixtures.T);
        return o;
    }

    @Test
    void backToReadyWithoutACourier() {
        Order o = assigned();

        o.release("new-token");

        assertThat(o.getStatus()).isEqualTo(OrderStatus.READY);
        assertThat(o.getCourierId()).isNull();
        assertThat(o.getAssignedAt()).isNull();
    }

    /** The first courier's QR no longer picks the order up. */
    @Test
    void theOldPickupQrStopsWorking() {
        Order o = assigned();

        o.release("new-token");

        assertThat(o.getPickupToken()).isEqualTo("new-token");
        o.assign(7L, OrderFixtures.T);
        assertThatThrownBy(() -> o.pickUp("pickup-token", OrderFixtures.T)).isInstanceOf(WrongCodeException.class);
        o.pickUp("new-token", OrderFixtures.T);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.PICKED_UP);
    }

    /** The first courier's incident is not the next courier's. */
    @Test
    void theIncidentGoesWithTheCourier() {
        Order o = assigned();
        o.reportIncident(TIAGO, IncidentKind.OTHER, "Furo no pneu", OrderFixtures.T);

        o.release("new-token");

        assertThat(o.getIncident()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "ASSIGNED", mode = Mode.EXCLUDE)
    void onlyBeforePickup(OrderStatus status) {
        Order o = OrderFixtures.order(status);

        assertThatThrownBy(() -> o.release("new-token")).isInstanceOf(IllegalStateException.class);
        assertThat(o.getStatus()).isEqualTo(status);
        assertThat(o.getPickupToken()).isEqualTo("pickup-token");
    }
}
