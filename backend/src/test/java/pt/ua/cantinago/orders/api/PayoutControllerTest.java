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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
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
import pt.ua.cantinago.orders.PayoutService;
import pt.ua.cantinago.orders.PeriodAlreadyPaidException;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.orders.domain.PayoutPeriod;
import pt.ua.cantinago.orders.domain.PayoutRun;

@WebMvcTest(PayoutController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class PayoutControllerTest {

    private static final LocalDate NOVEMBER = LocalDate.parse("2026-11-01");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PayoutService payouts;

    @MockitoBean
    private AccountService accounts;

    private PayoutRun run;

    private static RequestPostProcessor as(String subject, String role) {
        return jwt().jwt(j -> j.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @BeforeEach
    void setUp() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        ReflectionTestUtils.setField(o, "tip", new BigDecimal("0.50"));
        run = PayoutRun.of(PayoutPeriod.of(PayoutPeriod.Kind.MONTH, NOVEMBER), Instant.parse("2026-12-01T09:00:00Z"), 3L);
        run.pay(6L, List.of(o));
        ReflectionTestUtils.setField(run, "id", 1L);
        ReflectionTestUtils.setField(run.getPayouts().get(0), "id", 11L);
        when(accounts.findById(6L)).thenReturn(Optional.of(new UserAccount("Tiago Silva", "tiago@ua.test", Set.of(Role.COURIER))));
        when(accounts.findById(3L)).thenReturn(Optional.of(new UserAccount("Marta Ribeiro", "marta@ua.test", Set.of(Role.MANAGER))));
    }

    private static final String BODY = "{\"period\":\"MONTH\",\"start\":\"2026-11-01\"}";

    @Test
    void managerGeneratesThePayouts() throws Exception {
        when(payouts.generate(PayoutPeriod.Kind.MONTH, NOVEMBER, 3L)).thenReturn(run);

        mvc.perform(post("/api/payouts").with(as("3", "MANAGER")).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.period").value("MONTH"))
                .andExpect(jsonPath("$.start").value("2026-11-01"))
                .andExpect(jsonPath("$.end").value("2026-11-30"))
                .andExpect(jsonPath("$.generatedBy").value("Marta Ribeiro"))
                .andExpect(jsonPath("$.total").value(2.00))
                .andExpect(jsonPath("$.payouts[0].courierName").value("Tiago Silva"))
                .andExpect(jsonPath("$.payouts[0].deliveries").value(1))
                .andExpect(jsonPath("$.payouts[0].fees").value(1.50))
                .andExpect(jsonPath("$.payouts[0].tips").value(0.50))
                .andExpect(jsonPath("$.payouts[0].total").value(2.00));
    }

    @Test
    void adminGeneratesThePayoutsToo() throws Exception {
        when(payouts.generate(PayoutPeriod.Kind.MONTH, NOVEMBER, 1L)).thenReturn(run);

        mvc.perform(post("/api/payouts").with(as("1", "ADMIN")).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());
    }

    @Test
    void aCourierCannotGenerate() throws Exception {
        mvc.perform(post("/api/payouts").with(as("6", "COURIER")).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verify(payouts, never()).generate(any(), any(), anyLong());
    }

    @Test
    void withoutAStartIs400() throws Exception {
        mvc.perform(post("/api/payouts").with(as("3", "MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"MONTH\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void aPeriodAlreadyGeneratedIs409() throws Exception {
        when(payouts.generate(PayoutPeriod.Kind.MONTH, NOVEMBER, 3L))
                .thenThrow(new PeriodAlreadyPaidException(PayoutPeriod.of(PayoutPeriod.Kind.MONTH, NOVEMBER)));

        mvc.perform(post("/api/payouts").with(as("3", "MANAGER")).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void managerListsTheRuns() throws Exception {
        when(payouts.runs()).thenReturn(List.of(run));

        mvc.perform(get("/api/payouts").with(as("3", "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].payouts[0].courierId").value(6));
    }

    @Test
    void aCourierSeesOnlyTheirPayouts() throws Exception {
        when(payouts.mine(6L)).thenReturn(run.getPayouts());

        mvc.perform(get("/api/payouts/me").with(as("6", "COURIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(11))
                .andExpect(jsonPath("$[0].period").value("MONTH"))
                .andExpect(jsonPath("$[0].start").value("2026-11-01"))
                .andExpect(jsonPath("$[0].total").value(2.00));
        verify(payouts).mine(6L);
    }

    @Test
    void aCourierCannotListEveryone() throws Exception {
        mvc.perform(get("/api/payouts").with(as("6", "COURIER"))).andExpect(status().isForbidden());
    }

    @Test
    void withoutATokenIs401() throws Exception {
        mvc.perform(get("/api/payouts/me")).andExpect(status().isUnauthorized());
    }
}
