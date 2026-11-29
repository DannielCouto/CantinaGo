package pt.ua.cantinago.backoffice.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;

@WebMvcTest(RulesController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class RulesControllerTest {

    private static final UsageRules DEFAULTS =
            new UsageRules(120, 20, 15, new BigDecimal("10.00"), 15, new BigDecimal("0.50"), true, 24, 4);
    private static final String BODY = """
            {"maxRentalMinutes":150,"minBattery":20,"reservationMinutes":15,"deposit":10.00,
             "overtimeBlockMinutes":15,"overtimeBlockPrice":0.50,"safetyTrainingRequired":true,
             "slaNormalHours":24,"slaCriticalHours":4}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UsageRulesService rules;

    @MockitoBean
    private pt.ua.cantinago.backoffice.OrderRulesService orderRules;

    @Test
    void anyAuthenticatedUserReadsTheRules() throws Exception {
        when(rules.current()).thenReturn(DEFAULTS);

        mvc.perform(get("/api/rules").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_COURIER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxRentalMinutes").value(120))
                .andExpect(jsonPath("$.deposit").value(10.00));
    }

    @Test
    void managerUpdatesTheRules() throws Exception {
        UsageRules updated = new UsageRules(150, 20, 15, new BigDecimal("10.00"), 15, new BigDecimal("0.50"), true, 24, 4);
        when(rules.update(updated)).thenReturn(updated);

        mvc.perform(put("/api/rules").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxRentalMinutes").value(150));
    }

    @Test
    void courierCannotUpdateTheRules() throws Exception {
        mvc.perform(put("/api/rules").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_COURIER")))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verify(rules, never()).update(any());
    }

    @Test
    void invalidRulesAre400ProblemDetail() throws Exception {
        mvc.perform(put("/api/rules").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("\"minBattery\":20", "\"minBattery\":101")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verify(rules, never()).update(any());
    }

    @org.junit.jupiter.api.Test
    void courierCannotChangeTheOrderRules() throws Exception {
        mvc.perform(put("/api/rules/orders").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_COURIER")))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"serviceRadiusKm":3.0,"campusLatitude":40.63,"campusLongitude":-8.65,"campusFee":1.50,
                                 "addressFee":2.50,"minLeadMinutes":30,"maxOrdersNormalBike":2,"maxOrdersCargoBike":4,
                                 "acceptSeconds":60}"""))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(orderRules);
    }
}
