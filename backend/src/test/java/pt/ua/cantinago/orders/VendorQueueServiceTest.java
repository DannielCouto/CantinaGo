package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.backoffice.OrderRulesService;
import pt.ua.cantinago.catalog.CatalogService;
import pt.ua.cantinago.catalog.NotStaffOfVendorException;
import pt.ua.cantinago.catalog.domain.ServiceWindow;
import pt.ua.cantinago.catalog.domain.Vendor;
import pt.ua.cantinago.orders.domain.BuildingRepository;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.payments.PaymentService;

class VendorQueueServiceTest {

    private static final long FERNANDA = 9L;
    private static final Instant NOW = Instant.parse("2026-11-24T12:30:00Z");

    private final OrderRepository orders = mock(OrderRepository.class);
    private final CatalogService catalog = mock(CatalogService.class);
    private final PaymentService payments = mock(PaymentService.class);
    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(orders, mock(BuildingRepository.class), catalog, mock(OrderRulesService.class),
                payments, Clock.fixed(NOW, ZoneOffset.UTC));
        Vendor crasto = new Vendor("Cantina do Crasto",
                List.of(new ServiceWindow(LocalTime.of(11, 30), LocalTime.of(14, 30))), Set.of(FERNANDA));
        ReflectionTestUtils.setField(crasto, "id", 2L);
        when(catalog.vendor(2L)).thenReturn(crasto);
    }

    private Order stored(OrderStatus status) {
        Order o = pt.ua.cantinago.orders.domain.OrderFixtures.order(status);
        ReflectionTestUtils.setField(o, "id", 101L);
        when(orders.findById(101L)).thenReturn(Optional.of(o));
        when(orders.findByIdForUpdate(101L)).thenReturn(Optional.of(o));
        return o;
    }

    /** US4.1: paid, ready and assigned orders, by pickup time then creation (repository query). */
    @Test
    void queueOfThePointOfSale() {
        Order o = stored(OrderStatus.PAID);
        when(orders.findByVendorIdAndStatusInOrderByDeliverAtAscCreatedAtAsc(2L,
                List.of(OrderStatus.PAID, OrderStatus.READY, OrderStatus.ASSIGNED))).thenReturn(List.of(o));

        assertThat(service.queue(FERNANDA, 2L)).containsExactly(o);
    }

    /** US2.2: a paid order with a dish that sold out meanwhile is flagged. */
    @Test
    void aPaidOrderWithASoldOutDishIsFlagged() {
        when(catalog.soldOutProducts(2L)).thenReturn(Set.of(20L));

        assertThat(service.soldOutIn(stored(OrderStatus.PAID))).containsExactly("Francesinha");
    }

    @Test
    void aPaidOrderWithoutSoldOutDishesIsNotFlagged() {
        when(catalog.soldOutProducts(2L)).thenReturn(Set.of(21L));

        assertThat(service.soldOutIn(stored(OrderStatus.PAID))).isEmpty();
    }

    /** Once ready, the dish was already cooked: selling out changes nothing. */
    @Test
    void anOrderAlreadyPreparedIsNotFlagged() {
        when(catalog.soldOutProducts(2L)).thenReturn(Set.of(20L));

        assertThat(service.soldOutIn(stored(OrderStatus.READY))).isEmpty();
    }

    @Test
    void onlyItsStaffSeesTheQueue() {
        assertThatThrownBy(() -> service.queue(10L, 2L)).isInstanceOf(NotStaffOfVendorException.class);
    }

    @Test
    void staffMarksReady() {
        Order o = stored(OrderStatus.PAID);

        service.markReady(FERNANDA, 101L);

        assertThat(o.getStatus()).isEqualTo(OrderStatus.READY);
        assertThat(o.getReadyAt()).isEqualTo(NOW);
    }

    @Test
    void staffOfAnotherPointOfSaleCannotMarkReady() {
        Order o = stored(OrderStatus.PAID);

        assertThatThrownBy(() -> service.markReady(10L, 101L)).isInstanceOf(NotStaffOfVendorException.class);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.PAID);
    }

    /** US3.4 */
    @Test
    void customerCancelsAPaidOrderAndIsRefunded() {
        Order o = stored(OrderStatus.PAID);

        service.cancel(7L, 101L);

        assertThat(o.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        verify(payments).refundOrder(101L);
    }

    @Test
    void cancellingAnUnpaidOrderRefundsNothing() {
        stored(OrderStatus.AWAITING_PAYMENT);

        service.cancel(7L, 101L);

        verify(payments, never()).refundOrder(anyLong());
    }

    /** SCRUM-60: the customer rates their own delivered order, at the current time. */
    @Test
    void customerRatesTheirDelivery() {
        Order o = stored(OrderStatus.DELIVERED);

        service.rate(7L, 101L, 5, "Chegou quente");

        assertThat(o.getRating().stars()).isEqualTo(5);
        assertThat(o.getRating().ratedAt()).isEqualTo(NOW);
    }

    @Test
    void nobodyRatesSomeoneElsesOrder() {
        Order o = stored(OrderStatus.DELIVERED);

        assertThatThrownBy(() -> service.rate(8L, 101L, 5, "")).isInstanceOf(OrderNotFoundException.class);
        assertThat(o.getRating()).isNull();
    }

    /** SCRUM-64: paid orders, not cancelled ones, delivered in the last days up to now. */
    @Test
    void topDishesOfThePaidOrdersOfTheLastDays() {
        Order o = stored(OrderStatus.DELIVERED);
        when(orders.findByVendorIdAndStatusInAndDeliverAtGreaterThanEqualAndDeliverAtLessThan(2L,
                List.of(OrderStatus.PAID, OrderStatus.READY, OrderStatus.ASSIGNED, OrderStatus.PICKED_UP,
                        OrderStatus.DELIVERED),
                NOW.minus(java.time.Duration.ofDays(7)), NOW)).thenReturn(List.of(o));

        assertThat(service.topDishes(FERNANDA, 2L, 7))
                .containsExactly(new pt.ua.cantinago.orders.domain.TopDishes.DishCount(20L, "Francesinha", 1, 1));
    }

    @Test
    void onlyItsStaffSeesTheTopDishes() {
        assertThatThrownBy(() -> service.topDishes(10L, 2L, 7)).isInstanceOf(NotStaffOfVendorException.class);
    }
}
