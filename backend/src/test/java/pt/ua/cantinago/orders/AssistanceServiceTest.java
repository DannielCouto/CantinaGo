package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.orders.domain.IncidentKind;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.orders.domain.Proposal;
import pt.ua.cantinago.orders.domain.ProposalRepository;
import pt.ua.cantinago.orders.domain.ProposalStatus;
import pt.ua.cantinago.payments.PaymentService;

/** SCRUM-62 */
class AssistanceServiceTest {

    private static final long TIAGO = 6L;
    private static final long SOFIA = 4L;
    private static final Instant NOW = Instant.parse("2026-11-24T13:10:00Z");

    private final OrderRepository orders = mock(OrderRepository.class);
    private final PaymentService payments = mock(PaymentService.class);
    private final ProposalRepository proposals = mock(ProposalRepository.class);
    private final AssistanceService service =
            new AssistanceService(orders, proposals, payments, Clock.fixed(NOW, ZoneOffset.UTC));

    private Order stored(long id, OrderStatus status) {
        Order o = OrderFixtures.order(status);
        ReflectionTestUtils.setField(o, "id", id);
        ReflectionTestUtils.setField(o, "courierId", TIAGO);
        when(orders.findByIdForUpdate(id)).thenReturn(Optional.of(o));
        return o;
    }

    @Test
    void reportedOrdersComeFirstOldestReportFirst() {
        Order quiet = stored(1L, OrderStatus.ASSIGNED);
        Order late = stored(2L, OrderStatus.PICKED_UP);
        Order early = stored(3L, OrderStatus.PICKED_UP);
        late.reportIncident(TIAGO, IncidentKind.OTHER, "", NOW);
        early.reportIncident(TIAGO, IncidentKind.OTHER, "", NOW.minusSeconds(60));
        when(orders.findByStatusInOrderByDeliverAtAscCreatedAtAsc(
                List.of(OrderStatus.ASSIGNED, OrderStatus.PICKED_UP))).thenReturn(List.of(quiet, late, early));

        assertThat(service.inProgress()).containsExactly(early, late, quiet);
    }

    @Test
    void reportsAtTheCurrentTime() {
        Order o = stored(101L, OrderStatus.PICKED_UP);

        service.report(TIAGO, 101L, IncidentKind.CUSTOMER_ABSENT, "Ninguém abre");

        assertThat(o.getIncident().reportedAt()).isEqualTo(NOW);
    }

    @Test
    void confirmingDoesNotRefund() {
        Order o = stored(101L, OrderStatus.PICKED_UP);

        service.confirm(SOFIA, 101L, "Entregue na portaria");

        assertThat(o.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        verify(payments, never()).refundOrder(anyLong());
    }

    @Test
    void cancellingRefundsTheCustomer() {
        Order o = stored(101L, OrderStatus.PICKED_UP);

        service.cancel(SOFIA, 101L, "Cliente ausente");

        assertThat(o.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        verify(payments).refundOrder(101L);
    }

    @Test
    void anOrderAlreadyDeliveredIsNotRefunded() {
        stored(101L, OrderStatus.DELIVERED);

        assertThatThrownBy(() -> service.cancel(SOFIA, 101L, "x")).isInstanceOf(IllegalStateException.class);
        verify(payments, never()).refundOrder(anyLong());
    }

    /** SCRUM-50: back to the queue, with a new pickup QR, and never proposed to the same courier again. */
    @Test
    void releasingPutsTheOrderBackInTheQueue() {
        Order o = stored(101L, OrderStatus.ASSIGNED);
        Proposal accepted = Proposal.of(101L, TIAGO, NOW.minusSeconds(600), Duration.ofSeconds(60));
        accepted.accept();
        when(proposals.findFirstByOrderIdAndCourierIdAndStatus(101L, TIAGO, ProposalStatus.ACCEPTED))
                .thenReturn(Optional.of(accepted));

        service.release(101L);

        assertThat(o.getStatus()).isEqualTo(OrderStatus.READY);
        assertThat(o.getCourierId()).isNull();
        assertThat(o.getPickupToken()).isNotEqualTo("pickup-token").hasSizeGreaterThan(16);
        assertThat(accepted.getStatus()).isEqualTo(ProposalStatus.REFUSED);
        verify(payments, never()).refundOrder(anyLong());
    }

    @Test
    void aPickedUpOrderIsNotReleased() {
        Order o = stored(101L, OrderStatus.PICKED_UP);

        assertThatThrownBy(() -> service.release(101L)).isInstanceOf(IllegalStateException.class);
        assertThat(o.getCourierId()).isEqualTo(TIAGO);
    }

    @Test
    void unknownOrder() {
        assertThatThrownBy(() -> service.confirm(SOFIA, 999L, "x")).isInstanceOf(OrderNotFoundException.class);
    }
}
