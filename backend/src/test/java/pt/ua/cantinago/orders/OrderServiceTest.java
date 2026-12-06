package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.backoffice.OrderRules;
import pt.ua.cantinago.backoffice.OrderRulesService;
import pt.ua.cantinago.catalog.CatalogService;
import pt.ua.cantinago.catalog.domain.Product;
import pt.ua.cantinago.catalog.domain.ServiceWindow;
import pt.ua.cantinago.catalog.domain.Vendor;
import pt.ua.cantinago.orders.OrderService.LineRequest;
import pt.ua.cantinago.orders.OrderService.LocationRequest;
import pt.ua.cantinago.orders.domain.Building;
import pt.ua.cantinago.orders.domain.BuildingRepository;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.payments.PaymentDeclinedException;
import pt.ua.cantinago.payments.PaymentService;

class OrderServiceTest {

    private static final long INES = 7L;
    /** Tuesday 2026-11-24, 11:00 in Lisbon (UTC in winter). */
    private static final Instant TUESDAY_11 = Instant.parse("2026-11-24T11:00:00Z");
    private static final Instant TUESDAY_13 = Instant.parse("2026-11-24T13:00:00Z");

    private final OrderRepository orders = mock(OrderRepository.class);
    private final BuildingRepository buildings = mock(BuildingRepository.class);
    private final CatalogService catalog = mock(CatalogService.class);
    private final OrderRulesService rules = mock(OrderRulesService.class);
    private final PaymentService payments = mock(PaymentService.class);
    private OrderService service;
    private Vendor crasto;

    @BeforeEach
    void setUp() {
        service = new OrderService(orders, buildings, catalog, rules, payments, Clock.fixed(TUESDAY_11, ZoneOffset.UTC));
        when(rules.current()).thenReturn(OrderRules.defaults());
        crasto = new Vendor("Cantina do Crasto", List.of(new ServiceWindow(LocalTime.of(11, 30), LocalTime.of(14, 30))),
                Set.of(9L));
        ReflectionTestUtils.setField(crasto, "id", 2L);
        when(catalog.vendor(2L)).thenReturn(crasto);
        when(catalog.product(20L)).thenReturn(product(20L, 2L, "Francesinha", "4.50", false));
        when(catalog.product(21L)).thenReturn(product(21L, 2L, "Sopa do dia", "0.80", false));
        Building deti = new Building("Edifício 4 — DETI", 40.63331, -8.65954, List.of("4.2.15", "4.1.08"));
        ReflectionTestUtils.setField(deti, "id", 4L);
        when(buildings.findById(4L)).thenReturn(Optional.of(deti));
        when(orders.save(any())).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            if (o.getId() == null) {
                ReflectionTestUtils.setField(o, "id", 101L);
            }
            return o;
        });
    }

    private static Product product(long id, long vendorId, String name, String price, boolean soldOut) {
        Product p = new Product(vendorId, name, "", new BigDecimal(price));
        ReflectionTestUtils.setField(p, "id", id);
        p.setSoldOut(soldOut);
        return p;
    }

    private static LocationRequest room() {
        return new LocationRequest(4L, "4.2.15", null, null, null);
    }

    @Test
    void placesAnOrderAwaitingPayment() {
        Order o = service.place(INES, 2L, List.of(new LineRequest(20L, 2), new LineRequest(21L, 1)), room(), TUESDAY_13);

        assertThat(o.getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        assertThat(o.getItemsTotal()).isEqualByComparingTo("9.80");
        assertThat(o.getDeliveryFee()).isEqualByComparingTo("1.50");
        assertThat(o.total()).isEqualByComparingTo("11.30");
        assertThat(o.getLocation().describe()).isEqualTo("Edifício 4 — DETI, 4.2.15");
        assertThat(o.getDeliveryCode()).matches("\\d{4}");
        assertThat(o.getPickupToken()).hasSizeGreaterThanOrEqualTo(16);
    }

    /** US2.1: a dish can only be ordered for a day it is served on. */
    @Test
    void aDishNotServedOnTheDeliveryDayIsRefused() {
        Product wednesdays = new Product(2L, "Bacalhau com natas", "", new BigDecimal("3.90"),
                Set.of(DayOfWeek.WEDNESDAY));
        ReflectionTestUtils.setField(wednesdays, "id", 22L);
        when(catalog.product(22L)).thenReturn(wednesdays);

        assertThatThrownBy(() -> service.place(INES, 2L, List.of(new LineRequest(22L, 1)), room(), TUESDAY_13))
                .isInstanceOf(OrderRejectedException.class)
                .hasMessageContaining("Bacalhau com natas is not on the menu");
        assertThat(service.place(INES, 2L, List.of(new LineRequest(22L, 1)), room(),
                TUESDAY_13.plus(Duration.ofDays(1))).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
    }

    /** BR13: an address in the surrounding zone pays 2.50 EUR. */
    @Test
    void br13AddressPaysTheHigherFee() {
        Order o = service.place(INES, 2L, List.of(new LineRequest(20L, 1)),
                new LocationRequest(null, null, "Rua do Exemplo 1", 40.6400, -8.6500), TUESDAY_13);

        assertThat(o.getDeliveryFee()).isEqualByComparingTo("2.50");
    }

    @Test
    void br10AddressOutsideTheZoneIsRefused() {
        assertThatThrownBy(() -> service.place(INES, 2L, List.of(new LineRequest(20L, 1)),
                        new LocationRequest(null, null, "Ílhavo", 40.6000, -8.6700), TUESDAY_13))
                .isInstanceOf(OrderRejectedException.class)
                .hasMessageContaining("service zone");
        verify(orders, never()).save(any());
    }

    @Test
    void unknownRoomIsRefused() {
        assertThatThrownBy(() -> service.place(INES, 2L, List.of(new LineRequest(20L, 1)),
                        new LocationRequest(4L, "9.9.99", null, null, null), TUESDAY_13))
                .isInstanceOf(OrderRejectedException.class);
    }

    @Test
    void br15TooSoonIsRefused() {
        assertThatThrownBy(() -> service.place(INES, 2L, List.of(new LineRequest(20L, 1)), room(),
                        Instant.parse("2026-11-24T11:29:00Z")))
                .isInstanceOf(OrderRejectedException.class);
    }

    /** BR16: 14:31 is after the lunch window of the point of sale. */
    @Test
    void br16OutsideTheServiceHoursIsRefused() {
        assertThatThrownBy(() -> service.place(INES, 2L, List.of(new LineRequest(20L, 1)), room(),
                        Instant.parse("2026-11-24T14:31:00Z")))
                .isInstanceOf(OrderRejectedException.class);
    }

    /** US2.3, BR16: the staff stopped taking orders for after 13:30; the canteen still serves. */
    @Test
    void br16OutsideTheOrderingHoursIsRefused() {
        crasto.setOrderWindows(List.of(new ServiceWindow(LocalTime.of(11, 30), LocalTime.of(13, 30))));

        assertThatThrownBy(() -> service.place(INES, 2L, List.of(new LineRequest(20L, 1)), room(),
                        Instant.parse("2026-11-24T13:31:00Z")))
                .isInstanceOf(OrderRejectedException.class)
                .hasMessageContaining("does not take orders");
    }

    /** US2.1: a sold-out product cannot go in the order. */
    @Test
    void soldOutProductIsRefused() {
        when(catalog.product(20L)).thenReturn(product(20L, 2L, "Francesinha", "4.50", true));

        assertThatThrownBy(() -> service.place(INES, 2L, List.of(new LineRequest(20L, 1)), room(), TUESDAY_13))
                .isInstanceOf(OrderRejectedException.class)
                .hasMessageContaining("sold out");
    }

    @Test
    void productOfAnotherVendorIsRefused() {
        when(catalog.product(30L)).thenReturn(product(30L, 3L, "Tosta mista", "1.80", false));

        assertThatThrownBy(() -> service.place(INES, 2L, List.of(new LineRequest(30L, 1)), room(), TUESDAY_13))
                .isInstanceOf(OrderRejectedException.class);
    }

    /** US3.3: an accepted payment moves the order to paid. */
    @Test
    void payingMovesToPaid() {
        Order o = service.place(INES, 2L, List.of(new LineRequest(20L, 1)), room(), TUESDAY_13);
        when(orders.findById(101L)).thenReturn(Optional.of(o));

        service.pay(INES, 101L, PaymentMethod.MBWAY);

        assertThat(o.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(o.getPaymentMethod()).isEqualTo(PaymentMethod.MBWAY);
        verify(payments).chargeOrder(101L, new BigDecimal("6.00"));
    }

    /** A declined payment leaves the order awaiting payment (and off the canteen queue). */
    @Test
    void declinedPaymentKeepsTheOrderUnpaid() {
        Order o = service.place(INES, 2L, List.of(new LineRequest(20L, 1)), room(), TUESDAY_13);
        when(orders.findById(101L)).thenReturn(Optional.of(o));
        when(payments.chargeOrder(anyLong(), any())).thenThrow(new PaymentDeclinedException("declined"));

        assertThatThrownBy(() -> service.pay(INES, 101L, PaymentMethod.CARD)).isInstanceOf(PaymentDeclinedException.class);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
    }

    @Test
    void cannotPayTwice() {
        Order o = service.place(INES, 2L, List.of(new LineRequest(20L, 1)), room(), TUESDAY_13);
        when(orders.findById(101L)).thenReturn(Optional.of(o));
        service.pay(INES, 101L, PaymentMethod.MBWAY);

        assertThatThrownBy(() -> service.pay(INES, 101L, PaymentMethod.MBWAY)).isInstanceOf(IllegalStateException.class);
    }

    /** SCRUM-58: the tip is charged on its own and then counts for the courier (BR14). */
    @Test
    void tippingChargesTheTip() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        ReflectionTestUtils.setField(o, "id", 101L);
        when(orders.findByIdForUpdate(101L)).thenReturn(Optional.of(o));

        service.tip(INES, 101L, new BigDecimal("1.00"));

        verify(payments).chargeTip(101L, new BigDecimal("1.00"));
        assertThat(o.getTip()).isEqualByComparingTo("1.00");
        assertThat(o.courierEarning()).isEqualByComparingTo("2.50");
    }

    @Test
    void aDeclinedTipIsNotKept() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        ReflectionTestUtils.setField(o, "id", 101L);
        when(orders.findByIdForUpdate(101L)).thenReturn(Optional.of(o));
        when(payments.chargeTip(anyLong(), any())).thenThrow(new PaymentDeclinedException("declined"));

        assertThatThrownBy(() -> service.tip(INES, 101L, new BigDecimal("1.00")))
                .isInstanceOf(PaymentDeclinedException.class);
        assertThat(o.getTip()).isZero();
    }

    /** A tip the order refuses (wrong amount, twice, not delivered) is never charged. */
    @Test
    void aRefusedTipIsNotCharged() {
        Order o = OrderFixtures.order(OrderStatus.PICKED_UP);
        ReflectionTestUtils.setField(o, "id", 101L);
        when(orders.findByIdForUpdate(101L)).thenReturn(Optional.of(o));

        assertThatThrownBy(() -> service.tip(INES, 101L, new BigDecimal("1.00")))
                .isInstanceOf(IllegalStateException.class);
        verify(payments, never()).chargeTip(anyLong(), any());
    }

    @Test
    void onlyTheCustomerTipsTheirOrder() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        when(orders.findByIdForUpdate(101L)).thenReturn(Optional.of(o));

        assertThatThrownBy(() -> service.tip(8L, 101L, new BigDecimal("1.00")))
                .isInstanceOf(OrderNotFoundException.class);
        verify(payments, never()).chargeTip(anyLong(), any());
    }

    @Test
    void someoneElsesOrderIsNotFound() {
        Order o = service.place(INES, 2L, List.of(new LineRequest(20L, 1)), room(), TUESDAY_13);
        when(orders.findById(101L)).thenReturn(Optional.of(o));

        assertThatThrownBy(() -> service.mine(99L, 101L)).isInstanceOf(OrderNotFoundException.class);
    }
}
