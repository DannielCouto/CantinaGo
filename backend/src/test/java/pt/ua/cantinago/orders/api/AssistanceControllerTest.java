package pt.ua.cantinago.orders.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import pt.ua.cantinago.orders.domain.IncidentKind;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderStatus;

/** SCRUM-62 */
@WebMvcTest(AssistanceController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class AssistanceControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AssistanceService assistance;

    @MockitoBean
    private AccountService accounts;

    private Order order;

    @BeforeEach
    void setUp() {
        order = OrderFixtures.order(OrderStatus.PICKED_UP);
        ReflectionTestUtils.setField(order, "id", 101L);
        ReflectionTestUtils.setField(order, "courierId", 6L);
        when(accounts.findById(7L)).thenReturn(Optional.of(
                UserAccount.withId(7L, "Rui Matos", "rui@ua.test", Set.of(Role.CUSTOMER))));
        when(accounts.findById(6L)).thenReturn(Optional.of(
                UserAccount.withId(6L, "Tiago Almeida", "tiago@ua.test", Set.of(Role.COURIER))));
    }

    private static RequestPostProcessor as(String id, String role) {
        return jwt().jwt(j -> j.subject(id)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void operatorSeesWhoseOrderItIsAndWhatHappened() throws Exception {
        order.reportIncident(6L, IncidentKind.CUSTOMER_ABSENT, "Ninguém abre", OrderFixtures.T);
        when(assistance.inProgress()).thenReturn(List.of(order));

        mvc.perform(get("/api/assistance/orders").with(as("4", "OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(101))
                .andExpect(jsonPath("$[0].customerName").value("Rui Matos"))
                .andExpect(jsonPath("$[0].customerEmail").value("rui@ua.test"))
                .andExpect(jsonPath("$[0].courierName").value("Tiago Almeida"))
                .andExpect(jsonPath("$[0].total").value(6.00))
                .andExpect(jsonPath("$[0].incident.kind").value("CUSTOMER_ABSENT"))
                .andExpect(jsonPath("$[0].incident.description").value("Ninguém abre"))
                .andExpect(jsonPath("$[0].deliveryCode").doesNotExist());
    }

    @Test
    void operatorConfirmsAndCancels() throws Exception {
        when(assistance.confirm(4L, 101L, "Na portaria")).thenReturn(order);
        when(assistance.cancel(4L, 101L, "Ausente")).thenReturn(order);

        mvc.perform(post("/api/assistance/orders/101/confirm").with(as("4", "OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Na portaria\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/assistance/orders/101/cancel").with(as("4", "OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Ausente\"}"))
                .andExpect(status().isOk());

        verify(assistance).confirm(4L, 101L, "Na portaria");
        verify(assistance).cancel(4L, 101L, "Ausente");
    }

    @ParameterizedTest
    @ValueSource(strings = {"confirm", "cancel"})
    void theReasonIsRequired(String action) throws Exception {
        mvc.perform(post("/api/assistance/orders/101/" + action).with(as("4", "OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest());
        verify(assistance, never()).confirm(anyLong(), anyLong(), any());
        verify(assistance, never()).cancel(anyLong(), anyLong(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"COURIER", "CUSTOMER", "STAFF", "MANAGER", "TECHNICIAN", "ADMIN"})
    void nobodyElseAssists(String role) throws Exception {
        if (!role.equals("MANAGER")) { // SCRUM-50: the manager sees the list, to reassign orders
            mvc.perform(get("/api/assistance/orders").with(as("6", role))).andExpect(status().isForbidden());
        }
        for (String action : List.of("confirm", "cancel")) {
            mvc.perform(post("/api/assistance/orders/101/" + action).with(as("6", role))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    /** SCRUM-50: only the manager takes an order back from a courier. */
    @Test
    void managerReleasesAnOrder() throws Exception {
        Order ready = OrderFixtures.order(OrderStatus.READY);
        ReflectionTestUtils.setField(ready, "id", 101L);
        when(assistance.release(101L)).thenReturn(ready);

        mvc.perform(post("/api/assistance/orders/101/release").with(as("3", "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.courierName").value(""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"OPERATOR", "COURIER", "CUSTOMER"})
    void othersDoNotReleaseOrders(String role) throws Exception {
        mvc.perform(post("/api/assistance/orders/101/release").with(as("4", role)))
                .andExpect(status().isForbidden());
        verify(assistance, never()).release(anyLong());
    }

    @Test
    void managerSeesTheOrdersInCouriersHands() throws Exception {
        when(assistance.inProgress()).thenReturn(List.of(order));

        mvc.perform(get("/api/assistance/orders").with(as("3", "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(101));
    }
}
