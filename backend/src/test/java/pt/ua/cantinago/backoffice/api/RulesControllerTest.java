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
                                 "acceptSeconds":60,"kmPerBatteryPercent":0.5,"rangeMarginPercent":20,
                                 "minCouriersPerHour":2}"""))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(orderRules);
    }

    private static final String ORDER_BODY = """
            {"serviceRadiusKm":2.0,"campusLatitude":40.63128,"campusLongitude":-8.65744,"campusFee":1.50,
             "addressFee":2.50,"minLeadMinutes":30,"maxOrdersNormalBike":2,"maxOrdersCargoBike":4,
             "acceptSeconds":60,"kmPerBatteryPercent":0.4,"rangeMarginPercent":25,"minCouriersPerHour":3}""";

    /** SCRUM-49: the manager sets the BR18 range values with the other delivery rules. */
    @Test
    void managerSetsTheBatteryRange() throws Exception {
        pt.ua.cantinago.backoffice.OrderRules d = pt.ua.cantinago.backoffice.OrderRules.defaults();
        pt.ua.cantinago.backoffice.OrderRules expected = new pt.ua.cantinago.backoffice.OrderRules(
                d.serviceRadiusKm(), d.campusLatitude(), d.campusLongitude(), d.campusFee(), d.addressFee(),
                d.minLeadMinutes(), d.maxOrdersNormalBike(), d.maxOrdersCargoBike(), d.acceptSeconds(),
                new BigDecimal("0.4"), 25, 3);
        when(orderRules.update(any())).thenAnswer(i -> i.getArgument(0));

        mvc.perform(put("/api/rules/orders").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                        .contentType(MediaType.APPLICATION_JSON).content(ORDER_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kmPerBatteryPercent").value(0.4))
                .andExpect(jsonPath("$.rangeMarginPercent").value(25))
                .andExpect(jsonPath("$.minCouriersPerHour").value(3));
        org.mockito.ArgumentCaptor<pt.ua.cantinago.backoffice.OrderRules> sent =
                org.mockito.ArgumentCaptor.forClass(pt.ua.cantinago.backoffice.OrderRules.class);
        verify(orderRules).update(sent.capture());
        org.assertj.core.api.Assertions.assertThat(sent.getValue()).usingRecursiveComparison()
                .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
    }

    @Test
    void zeroRangeOrNegativeMarginIs400() throws Exception {
        for (String body : new String[] {
            ORDER_BODY.replace("\"kmPerBatteryPercent\":0.4", "\"kmPerBatteryPercent\":0"),
            ORDER_BODY.replace("\"rangeMarginPercent\":25", "\"rangeMarginPercent\":-1"),
            ORDER_BODY.replace(",\"kmPerBatteryPercent\":0.4", ""),
            // review fix: values the column cannot hold are 400, not a 500 from the database
            ORDER_BODY.replace("\"kmPerBatteryPercent\":0.4", "\"kmPerBatteryPercent\":1000"),
            ORDER_BODY.replace("\"kmPerBatteryPercent\":0.4", "\"kmPerBatteryPercent\":0.015"),
            // SCRUM-46
            ORDER_BODY.replace("\"minCouriersPerHour\":3", "\"minCouriersPerHour\":-1")}) {
            mvc.perform(put("/api/rules/orders").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
        verify(orderRules, never()).update(any());
    }

    /** SCRUM-53: the manager sets the service area on the map: centre and radius only. */
    @Test
    void managerSetsTheServiceArea() throws Exception {
        pt.ua.cantinago.backoffice.OrderRules moved = pt.ua.cantinago.backoffice.OrderRules.defaults()
                .withServiceArea(new BigDecimal("1.5"), 40.63331, -8.65954);
        when(orderRules.setServiceArea(new BigDecimal("1.5"), 40.63331, -8.65954)).thenReturn(moved);

        mvc.perform(put("/api/rules/orders/service-area")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"radiusKm\":1.5,\"latitude\":40.63331,\"longitude\":-8.65954}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceRadiusKm").value(1.5))
                .andExpect(jsonPath("$.campusLatitude").value(40.63331));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
        "{\"radiusKm\":0.4,\"latitude\":40.63,\"longitude\":-8.65}",
        "{\"radiusKm\":10.1,\"latitude\":40.63,\"longitude\":-8.65}",
        "{\"radiusKm\":1.55,\"latitude\":40.63,\"longitude\":-8.65}",
        "{\"radiusKm\":1.5,\"longitude\":-8.65}",
        "{\"radiusKm\":1.5,\"latitude\":91,\"longitude\":-8.65}"})
    void aServiceAreaFrom500MetresTo10KmWithACentre(String body) throws Exception {
        mvc.perform(put("/api/rules/orders/service-area")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(orderRules);
    }

    @Test
    void theRadiusBoundsAreAccepted() throws Exception {
        when(orderRules.setServiceArea(any(), org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.anyDouble())).thenReturn(pt.ua.cantinago.backoffice.OrderRules.defaults());
        for (String radius : new String[] {"0.5", "10.0"}) {
            mvc.perform(put("/api/rules/orders/service-area")
                            .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"radiusKm\":" + radius + ",\"latitude\":40.63,\"longitude\":-8.65}"))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void onlyTheManagerSetsTheServiceArea() throws Exception {
        mvc.perform(put("/api/rules/orders/service-area")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_OPERATOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"radiusKm\":1.5,\"latitude\":40.63,\"longitude\":-8.65}"))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(orderRules);
    }
}
