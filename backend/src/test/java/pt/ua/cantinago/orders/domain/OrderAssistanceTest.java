package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;

/** SCRUM-62: the courier reports an incident and the assistance closes the order. */
class OrderAssistanceTest {

    private static final long TIAGO = 6L;
    private static final long SOFIA = 4L;

    private static Order assigned() {
        Order o = OrderFixtures.order(OrderStatus.READY);
        o.assign(TIAGO, OrderFixtures.T);
        return o;
    }

    private static Order pickedUp() {
        Order o = assigned();
        o.pickUp("pickup-token", OrderFixtures.T);
        return o;
    }

    @Test
    void reportingKeepsTheIncidentAndTheState() {
        Order o = pickedUp();

        o.reportIncident(TIAGO, IncidentKind.CUSTOMER_ABSENT, "Ninguém abre", OrderFixtures.T);

        assertThat(o.getIncident())
                .isEqualTo(new Incident(IncidentKind.CUSTOMER_ABSENT, "Ninguém abre", OrderFixtures.T));
        assertThat(o.getStatus()).isEqualTo(OrderStatus.PICKED_UP);
    }

    @Test
    void anAccidentCanHappenBeforePickup() {
        Order o = assigned();

        o.reportIncident(TIAGO, IncidentKind.ACCIDENT, "", OrderFixtures.T);

        assertThat(o.getIncident().kind()).isEqualTo(IncidentKind.ACCIDENT);
    }

    @Test
    void onlyTheCourierOfTheOrderReports() {
        Order o = pickedUp();

        assertThatThrownBy(() -> o.reportIncident(99L, IncidentKind.OTHER, "", OrderFixtures.T))
                .isInstanceOf(IllegalStateException.class);
        assertThat(o.getIncident()).isNull();
    }

    @Test
    void aSecondReportDoesNotReplaceTheFirst() {
        Order o = pickedUp();
        o.reportIncident(TIAGO, IncidentKind.CUSTOMER_ABSENT, "", OrderFixtures.T);

        assertThatThrownBy(() -> o.reportIncident(TIAGO, IncidentKind.ACCIDENT, "", OrderFixtures.T))
                .isInstanceOf(IllegalStateException.class);
        assertThat(o.getIncident().kind()).isEqualTo(IncidentKind.CUSTOMER_ABSENT);
    }

    @Test
    void aDeliveredOrderHasNoIncidentToReport() {
        Order o = pickedUp();
        o.deliver(TIAGO, "4821", OrderFixtures.T);

        assertThatThrownBy(() -> o.reportIncident(TIAGO, IncidentKind.OTHER, "", OrderFixtures.T))
                .isInstanceOf(IllegalStateException.class);
    }

    /** BR14: confirmed by the assistance, it is a delivery like any other. */
    @Test
    void assistanceConfirmsADeliveryWithoutTheCode() {
        Order o = pickedUp();

        o.confirmByAssistance(SOFIA, "Cliente sem telemóvel", OrderFixtures.T);

        assertThat(o.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(o.getDeliveredAt()).isEqualTo(OrderFixtures.T);
        assertThat(o.courierEarning()).isEqualByComparingTo("1.50");
        assertThat(o.getAssistance()).isEqualTo(new Assistance(SOFIA, "Cliente sem telemóvel", OrderFixtures.T));
    }

    /** What was never picked up cannot have been delivered. */
    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "PICKED_UP", mode = Mode.EXCLUDE)
    void assistanceOnlyConfirmsPickedUpOrders(OrderStatus status) {
        Order o = OrderFixtures.order(status);

        assertThatThrownBy(() -> o.confirmByAssistance(SOFIA, "x", OrderFixtures.T))
                .isInstanceOf(IllegalStateException.class);
        assertThat(o.getStatus()).isEqualTo(status);
        assertThat(o.getAssistance()).isNull();
    }

    /** BR14: a cancelled order earns nothing. */
    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"ASSIGNED", "PICKED_UP"})
    void assistanceCancelsAnOrderInTheCouriersHands(OrderStatus status) {
        Order o = OrderFixtures.order(status);

        o.cancelByAssistance(SOFIA, "Cliente ausente", OrderFixtures.T);

        assertThat(o.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(o.courierEarning()).isEqualByComparingTo("0.00");
        assertThat(o.getAssistance()).isEqualTo(new Assistance(SOFIA, "Cliente ausente", OrderFixtures.T));
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"ASSIGNED", "PICKED_UP"}, mode = Mode.EXCLUDE)
    void assistanceDoesNotCancelOtherOrders(OrderStatus status) {
        Order o = OrderFixtures.order(status);

        assertThatThrownBy(() -> o.cancelByAssistance(SOFIA, "x", OrderFixtures.T))
                .isInstanceOf(IllegalStateException.class);
        assertThat(o.getStatus()).isEqualTo(status);
        assertThat(o.getAssistance()).isNull();
    }
}
