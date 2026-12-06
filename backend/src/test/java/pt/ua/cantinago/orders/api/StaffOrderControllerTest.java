package pt.ua.cantinago.orders.api;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.orders.OrderService;
import pt.ua.cantinago.orders.ProblemService;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderStatus;

@WebMvcTest({StaffOrderController.class, OrderController.class})
@Import({SecurityConfig.class, ClockConfig.class})
class StaffOrderControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ProblemService problems;

    @MockitoBean
    private OrderService orders;

    /** SCRUM-39: needed by OrderController in this slice. */
    @MockitoBean
    private pt.ua.cantinago.orders.ArrivalService arrival;

    private static RequestPostProcessor fernanda() {
        return jwt().jwt(j -> j.subject("9")).authorities(new SimpleGrantedAuthority("ROLE_STAFF"));
    }

    private static Order order(OrderStatus status) {
        Order o = OrderFixtures.order(status);
        ReflectionTestUtils.setField(o, "id", 101L);
        return o;
    }

    /** US4.1: the queue never shows the customer's delivery code. */
    @Test
    void staffSeesTheQueueWithoutDeliveryCodes() throws Exception {
        when(orders.queue(9L, 2L)).thenReturn(List.of(order(OrderStatus.PAID)));

        mvc.perform(get("/api/vendors/2/orders").with(fernanda()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(101))
                .andExpect(jsonPath("$[0].lines[0].productName").value("Francesinha"))
                .andExpect(jsonPath("$[0].deliveryCode").doesNotExist())
                .andExpect(jsonPath("$[0].pickupToken").doesNotExist());
    }

    /** US2.2 */
    @Test
    void theQueueNamesTheSoldOutDishesOfAnOrder() throws Exception {
        Order o = order(OrderStatus.PAID);
        when(orders.queue(9L, 2L)).thenReturn(List.of(o));
        when(orders.soldOutIn(o)).thenReturn(List.of("Francesinha"));

        mvc.perform(get("/api/vendors/2/orders").with(fernanda()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].soldOut[0]").value("Francesinha"));
    }

    /** US4.2 */
    @Test
    void staffMarksReady() throws Exception {
        Order ready = order(OrderStatus.PAID);
        ready.markReady(OrderFixtures.T);
        when(orders.markReady(9L, 101L)).thenReturn(ready);

        mvc.perform(post("/api/orders/101/ready").with(fernanda()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));
    }

    @Test
    void customerCannotMarkReady() throws Exception {
        mvc.perform(post("/api/orders/101/ready")
                        .with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
    }

    /** US3.4 */
    @Test
    void customerCancels() throws Exception {
        Order o = order(OrderStatus.PAID);
        o.cancel();
        when(orders.cancel(7L, 101L)).thenReturn(o);

        mvc.perform(post("/api/orders/101/cancel")
                        .with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void cancellingAfterPreparationIs409() throws Exception {
        when(orders.cancel(7L, 101L)).thenThrow(new IllegalStateException("Order 101 is READY and can no longer be cancelled"));

        mvc.perform(post("/api/orders/101/cancel")
                        .with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isConflict());
    }

    /** SCRUM-64 */
    @Test
    void staffSeesTheTopDishes() throws Exception {
        when(orders.topDishes(9L, 2L, 30)).thenReturn(
                List.of(new pt.ua.cantinago.orders.domain.TopDishes.DishCount(20L, "Francesinha", 12, 9)));

        mvc.perform(get("/api/vendors/2/top-dishes").param("days", "30").with(fernanda()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Francesinha"))
                .andExpect(jsonPath("$[0].quantity").value(12))
                .andExpect(jsonPath("$[0].orders").value(9));
    }

    @Test
    void theTopDishesDefaultToTheLastWeek() throws Exception {
        when(orders.topDishes(9L, 2L, 7)).thenReturn(List.of());

        mvc.perform(get("/api/vendors/2/top-dishes").with(fernanda())).andExpect(status().isOk());
        org.mockito.Mockito.verify(orders).topDishes(9L, 2L, 7);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"0", "91"})
    void fromOneTo90Days(String days) throws Exception {
        mvc.perform(get("/api/vendors/2/top-dishes").param("days", days).with(fernanda()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customersDoNotSeeTheTopDishes() throws Exception {
        mvc.perform(get("/api/vendors/2/top-dishes")
                        .with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
    }
}
