package pt.ua.cantinago.orders.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.orders.AssistanceService;
import pt.ua.cantinago.orders.CannotTakeOrderException;
import pt.ua.cantinago.orders.DispatchService;
import pt.ua.cantinago.orders.Earnings;
import pt.ua.cantinago.orders.OrderService;
import pt.ua.cantinago.orders.domain.CourierAvailability;
import pt.ua.cantinago.orders.domain.IncidentKind;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.orders.domain.Proposal;
import pt.ua.cantinago.orders.domain.WrongCodeException;

@WebMvcTest({DeliveryController.class, StaffOrderController.class})
@Import({SecurityConfig.class, ClockConfig.class})
class DeliveryControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DispatchService dispatch;

    @MockitoBean
    private AssistanceService assistance;

    @MockitoBean
    private OrderService orders;

    /** SCRUM-39: needed by OrderController in this slice. */
    @MockitoBean
    private pt.ua.cantinago.orders.ArrivalService arrival;

    @MockitoBean
    private AccountService accounts;

    @MockitoBean
    private pt.ua.cantinago.orders.DirectionsService directions;

    private static RequestPostProcessor tiago() {
        return jwt().jwt(j -> j.subject("6")).authorities(new SimpleGrantedAuthority("ROLE_COURIER"));
    }

    private static Order order(OrderStatus status) {
        Order o = OrderFixtures.order(status);
        ReflectionTestUtils.setField(o, "id", 101L);
        return o;
    }

    @Test
    void courierGetsAnOffer() throws Exception {
        when(dispatch.offer(6L)).thenReturn(Optional.of(Proposal.of(101L, 6L, OrderFixtures.T, Duration.ofSeconds(60))));
        when(dispatch.order(101L)).thenReturn(order(OrderStatus.READY));

        mvc.perform(post("/api/deliveries/offer").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(101))
                .andExpect(jsonPath("$.vendorName").value("Cantina do Crasto"))
                .andExpect(jsonPath("$.fee").value(1.50))
                .andExpect(jsonPath("$.expiresAt").value("2026-11-24T12:01:00Z"))
                .andExpect(jsonPath("$.groupsWith").doesNotExist());
    }

    /** SCRUM-48: the offer says which accepted order it goes with in one trip. */
    @Test
    void anOfferForTheSameDestinationSaysWhichOrderItJoins() throws Exception {
        Order o = order(OrderStatus.READY);
        when(dispatch.offer(6L)).thenReturn(Optional.of(Proposal.of(101L, 6L, OrderFixtures.T, Duration.ofSeconds(60))));
        when(dispatch.order(101L)).thenReturn(o);
        when(dispatch.groupedWith(6L, o)).thenReturn(Optional.of(100L));

        mvc.perform(post("/api/deliveries/offer").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groupsWith").value(100));
    }

    /** US4.2 */
    @Test
    void courierSeesHowManyOrdersAreWaiting() throws Exception {
        when(dispatch.waiting(6L)).thenReturn(2);

        mvc.perform(get("/api/deliveries/waiting").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2));
    }

    @Test
    void noOfferIs204() throws Exception {
        when(dispatch.offer(6L)).thenReturn(Optional.empty());

        mvc.perform(post("/api/deliveries/offer").with(tiago())).andExpect(status().isNoContent());
    }

    /** The courier sees the pickup QR, never the customer's code. */
    @Test
    void acceptReturnsTheOrderWithItsQr() throws Exception {
        Order o = order(OrderStatus.READY);
        o.assign(6L, OrderFixtures.T);
        when(dispatch.accept(6L, 101L)).thenReturn(o);

        mvc.perform(post("/api/deliveries/101/accept").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.pickupToken").value("pickup-token"))
                .andExpect(jsonPath("$.deliveryCode").doesNotExist());
    }

    /** SCRUM-583 */
    @Test
    void acceptedOrdersCarryTheCustomerName() throws Exception {
        Order o = order(OrderStatus.READY);
        o.assign(6L, OrderFixtures.T);
        customerOf(o, "Rui Matos");
        when(dispatch.accept(6L, 101L)).thenReturn(o);
        when(dispatch.carrying(6L)).thenReturn(List.of(o));

        mvc.perform(post("/api/deliveries/101/accept").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerName").value("Rui Matos"));
        mvc.perform(get("/api/deliveries").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].customerName").value("Rui Matos"));
    }

    /** SCRUM-583: the courier may still refuse, so the offer does not say whose order it is. */
    @Test
    void offerDoesNotCarryTheCustomerName() throws Exception {
        Order o = order(OrderStatus.READY);
        customerOf(o, "Rui Matos");
        when(dispatch.offer(6L)).thenReturn(Optional.of(Proposal.of(101L, 6L, OrderFixtures.T, Duration.ofSeconds(60))));
        when(dispatch.order(101L)).thenReturn(o);

        mvc.perform(post("/api/deliveries/offer").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Rui Matos"))));
    }

    private void customerOf(Order o, String name) {
        when(accounts.findById(o.getCustomerId())).thenReturn(Optional.of(
                UserAccount.withId(o.getCustomerId(), name, "rui@ua.test", Set.of(Role.CUSTOMER))));
    }

    @Test
    void br8RefusalIs409() throws Exception {
        when(dispatch.accept(6L, 101L)).thenThrow(new CannotTakeOrderException("A normal e-bike carries at most 2 orders at once"));

        mvc.perform(post("/api/deliveries/101/accept").with(tiago())).andExpect(status().isConflict());
    }

    @Test
    void refuse() throws Exception {
        mvc.perform(post("/api/deliveries/101/refuse").with(tiago())).andExpect(status().isNoContent());
        verify(dispatch).refuse(6L, 101L);
    }

    @Test
    void wrongDeliveryCodeIs422() throws Exception {
        when(dispatch.deliver(6L, 101L, "1111")).thenThrow(new WrongCodeException("Wrong delivery code"));

        mvc.perform(post("/api/deliveries/101/deliver").with(tiago())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"1111\"}"))
                .andExpect(status().isUnprocessableContent());
    }

    /** SCRUM-62 */
    @Test
    void courierReportsAnIncident() throws Exception {
        Order o = order(OrderStatus.READY);
        o.assign(6L, OrderFixtures.T);
        o.reportIncident(6L, IncidentKind.CUSTOMER_ABSENT, "Ninguém abre", OrderFixtures.T);
        when(assistance.report(6L, 101L, IncidentKind.CUSTOMER_ABSENT, "Ninguém abre")).thenReturn(o);

        mvc.perform(post("/api/deliveries/101/incident").with(tiago()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"CUSTOMER_ABSENT\",\"description\":\"Ninguém abre\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incident.kind").value("CUSTOMER_ABSENT"));
    }

    @Test
    void anIncidentNeedsItsKind() throws Exception {
        mvc.perform(post("/api/deliveries/101/incident").with(tiago()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"x\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void earnings() throws Exception {
        when(dispatch.earnings(6L)).thenReturn(new Earnings(List.of(), new BigDecimal("4.00"), new BigDecimal("5.50"),
                new BigDecimal("7.00"), null, 0));

        mvc.perform(get("/api/earnings").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.today").value(4.00))
                .andExpect(jsonPath("$.thisMonth").value(5.50));
    }

    @Test
    void customerCannotTakeDeliveries() throws Exception {
        mvc.perform(post("/api/deliveries/offer")
                        .with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
    }

    /** US4.3 */
    @Test
    void staffReadsTheQr() throws Exception {
        Order o = order(OrderStatus.READY);
        o.assign(6L, OrderFixtures.T);
        o.pickUp("pickup-token", OrderFixtures.T);
        when(orders.pickUp(9L, 101L, "pickup-token")).thenReturn(o);

        mvc.perform(post("/api/orders/101/pickup")
                        .with(jwt().jwt(j -> j.subject("9")).authorities(new SimpleGrantedAuthority("ROLE_STAFF")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"pickup-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PICKED_UP"));
    }

    /** SCRUM-44: a courier who never switched is unavailable. */
    @Test
    void availabilityDefaultsToOff() throws Exception {
        when(dispatch.availability(6L)).thenReturn(CourierAvailability.never(6L));

        mvc.perform(get("/api/couriers/me/availability").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.changedAt").doesNotExist());
    }

    @Test
    void courierSwitchesOn() throws Exception {
        when(dispatch.setAvailable(6L, true)).thenReturn(CourierAvailability.of(6L, true, OrderFixtures.T));

        mvc.perform(put("/api/couriers/me/availability").with(tiago())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"available\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.changedAt").value("2026-11-24T12:00:00Z"));
        verify(dispatch).setAvailable(6L, true);
    }

    @Test
    void switchingWithoutTheFlagIs400() throws Exception {
        mvc.perform(put("/api/couriers/me/availability").with(tiago())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerCannotSwitchAvailability() throws Exception {
        mvc.perform(put("/api/couriers/me/availability")
                        .with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"available\": true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void availabilityWithoutTokenIs401() throws Exception {
        mvc.perform(get("/api/couriers/me/availability")).andExpect(status().isUnauthorized());
    }

    /** SCRUM-52: each order in hand says where to ride to and how to find the entrance. */
    @Test
    void ordersInHandCarryTheDirectionsToTheEntrance() throws Exception {
        Order o = order(OrderStatus.READY);
        o.assign(6L, OrderFixtures.T);
        when(dispatch.carrying(6L)).thenReturn(List.of(o));
        when(directions.to(o)).thenReturn(new pt.ua.cantinago.orders.domain.Directions(40.6331, -8.6594,
                "Porta principal, junto ao parque de bicicletas"));

        mvc.perform(get("/api/deliveries").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].directions.latitude").value(40.6331))
                .andExpect(jsonPath("$[0].directions.longitude").value(-8.6594))
                .andExpect(jsonPath("$[0].directions.note").value("Porta principal, junto ao parque de bicicletas"));
    }
}
