package pt.ua.cantinago.orders.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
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
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.orders.OrderRejectedException;
import pt.ua.cantinago.orders.OrderService;
import pt.ua.cantinago.orders.ProblemService;
import pt.ua.cantinago.orders.OrderService.LineRequest;
import pt.ua.cantinago.orders.OrderService.LocationRequest;
import pt.ua.cantinago.orders.PaymentMethod;
import pt.ua.cantinago.orders.domain.Building;
import pt.ua.cantinago.orders.domain.DeliveryLocation;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderLine;
import pt.ua.cantinago.orders.domain.OrderStatus;

@WebMvcTest(OrderController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class OrderControllerTest {

    private static final Instant AT = Instant.parse("2026-11-24T13:05:00Z");
    private static final String BODY = """
            {"vendorId":2,"lines":[{"productId":20,"quantity":1}],
             "location":{"buildingId":4,"room":"4.2.15"},"deliverAt":"2026-11-24T13:05:00Z"}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ProblemService problems;

    @MockitoBean
    private OrderService orders;

    @MockitoBean
    private pt.ua.cantinago.orders.ArrivalService arrival;

    private static RequestPostProcessor ines() {
        return jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    private static Order order() {
        Order o = new Order(7L, 2L, "Cantina do Crasto",
                List.of(new OrderLine(20L, "Francesinha", new BigDecimal("4.50"), 1)),
                DeliveryLocation.campus(4L, "Edifício 4 — DETI", "4.2.15", 40.63, -8.65), AT,
                Instant.parse("2026-11-24T10:50:00Z"), new BigDecimal("1.50"), "4821", "token-secret-123456");
        ReflectionTestUtils.setField(o, "id", 101L);
        return o;
    }

    /** US3.1, US3.2 */
    @Test
    void customerPlacesAnOrder() throws Exception {
        when(orders.place(7L, 2L, List.of(new LineRequest(20L, 1)), new LocationRequest(4L, "4.2.15", null, null, null),
                AT)).thenReturn(order());

        mvc.perform(post("/api/orders").with(ines()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AWAITING_PAYMENT"))
                .andExpect(jsonPath("$.total").value(6.00))
                .andExpect(jsonPath("$.deliveryFee").value(1.50))
                .andExpect(jsonPath("$.location").value("Edifício 4 — DETI, 4.2.15"))
                .andExpect(jsonPath("$.deliveryCode").value("4821"))
                .andExpect(jsonPath("$.pickupToken").doesNotExist());
    }

    @Test
    void ruleViolationIs422() throws Exception {
        when(orders.place(anyLong(), anyLong(), any(), any(), any()))
                .thenThrow(new OrderRejectedException("The address is outside the service zone"));

        mvc.perform(post("/api/orders").with(ines()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("The address is outside the service zone"));
    }

    @Test
    void anOrderNeedsProducts() throws Exception {
        mvc.perform(post("/api/orders").with(ines()).contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("[{\"productId\":20,\"quantity\":1}]", "[]")))
                .andExpect(status().isBadRequest());
        verify(orders, never()).place(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void courierWithoutCustomerRoleCannotOrder() throws Exception {
        mvc.perform(post("/api/orders")
                        .with(jwt().jwt(j -> j.subject("3")).authorities(new SimpleGrantedAuthority("ROLE_TECHNICIAN")))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    /** US3.3 */
    @Test
    void customerPaysWithMbway() throws Exception {
        Order paid = order();
        paid.markPaid(PaymentMethod.MBWAY);
        when(orders.pay(7L, 101L, PaymentMethod.MBWAY)).thenReturn(paid);

        mvc.perform(post("/api/orders/101/payment").with(ines()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"MBWAY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));
    }

    /** US3.5 */
    @Test
    void customerFollowsTheOrder() throws Exception {
        when(orders.mine(7L, 101L)).thenReturn(order());

        mvc.perform(get("/api/orders/101").with(ines()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendorName").value("Cantina do Crasto"))
                .andExpect(jsonPath("$.lines[0].productName").value("Francesinha"));
    }

    /** SCRUM-39: the order and the list both say when the courier is about to arrive. */
    @Test
    void theCustomerSeesTheCourierArriving() throws Exception {
        pt.ua.cantinago.orders.domain.Order arriving = order();
        pt.ua.cantinago.orders.domain.Order other = order();
        when(orders.mine(7L, 101L)).thenReturn(arriving);
        when(orders.myOrders(7L)).thenReturn(List.of(arriving, other));
        when(arrival.isArriving(arriving)).thenReturn(true);

        mvc.perform(get("/api/orders/101").with(ines()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courierArriving").value(true));
        mvc.perform(get("/api/orders").with(ines()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].courierArriving").value(true))
                .andExpect(jsonPath("$[1].courierArriving").value(false));
    }

    /** US8.1 */
    @Test
    void buildingsWithRooms() throws Exception {
        Building b = new Building("Edifício 4 — DETI", 40.63, -8.65, List.of("4.1.08", "4.2.15"));
        ReflectionTestUtils.setField(b, "id", 4L);
        when(orders.buildings()).thenReturn(List.of(b));

        mvc.perform(get("/api/buildings").with(ines()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rooms[1]").value("4.2.15"));
    }

    /** SCRUM-60 */
    @Test
    void customerRatesADelivery() throws Exception {
        Order o = order();
        ReflectionTestUtils.setField(o, "status", OrderStatus.DELIVERED);
        o.rate(4, "Chegou quente", OrderFixtures.T);
        when(orders.rate(7L, 101L, 4, "Chegou quente")).thenReturn(o);

        mvc.perform(post("/api/orders/101/rating").with(ines()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stars\":4,\"comment\":\"Chegou quente\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating.stars").value(4))
                .andExpect(jsonPath("$.rating.comment").value("Chegou quente"));
    }

    @Test
    void theCommentIsOptionalButShort() throws Exception {
        mvc.perform(post("/api/orders/101/rating").with(ines()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stars\":4,\"comment\":\"" + "x".repeat(301) + "\"}"))
                .andExpect(status().isBadRequest());
        verify(orders, never()).rate(anyLong(), anyLong(), anyInt(), any());
    }

    /** SCRUM-58: a tip on a delivered order. */
    @Test
    void aCustomerTipsTheCourier() throws Exception {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        ReflectionTestUtils.setField(o, "id", 101L);
        o.tip(new BigDecimal("1.00"));
        when(orders.tip(7L, 101L, new BigDecimal("1.00"))).thenReturn(o);

        mvc.perform(post("/api/orders/101/tip").with(ines()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tip").value(1.00))
                .andExpect(jsonPath("$.total").value(7.00));
    }

    @Test
    void aTipNeedsAnAmount() throws Exception {
        mvc.perform(post("/api/orders/101/tip").with(ines()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verify(orders, never()).tip(anyLong(), anyLong(), any());
    }
}
