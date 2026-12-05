package pt.ua.cantinago.backoffice.api;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.backoffice.metrics.ApiStats;
import pt.ua.cantinago.backoffice.metrics.EndpointStats;
import pt.ua.cantinago.backoffice.metrics.TechnicalMetrics;
import pt.ua.cantinago.backoffice.metrics.TechnicalMetricsService;
import pt.ua.cantinago.backoffice.metrics.TelemetryStats;

/** US11.4: only the service manager and the platform admin see the technical metrics. */
@WebMvcTest(TechnicalMetricsController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class TechnicalMetricsControllerTest {

    private static final Instant SINCE = Instant.parse("2026-12-05T09:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TechnicalMetricsService service;

    private static RequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject("1")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private void someMetrics() {
        EndpointStats reservations =
                new EndpointStats("POST", "/api/reservations", 4, 0, 0.0, 400L, 120.0, 380.0, 500L, 1.0);
        ApiStats api = new ApiStats(4, 0, 0.0, 1, 400L, 120.0, 380.0, List.of(reservations));
        TelemetryStats telemetry = new TelemetryStats(10, 100L, 21.0, 90.0, 5000, 1.0, SINCE.plusSeconds(60));
        when(service.metrics()).thenReturn(new TechnicalMetrics(SINCE, SINCE.plusSeconds(120), api, telemetry));
    }

    @Test
    void managerSeesTheMetrics() throws Exception {
        someMetrics();

        mvc.perform(get("/api/kpis/technical").with(as("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.since").value("2026-12-05T09:00:00Z"))
                .andExpect(jsonPath("$.api.endpoints[0].path").value("/api/reservations"))
                .andExpect(jsonPath("$.api.endpoints[0].sloMs").value(500))
                .andExpect(jsonPath("$.telemetry.sloMs").value(5000));
    }

    @Test
    void adminSeesTheMetrics() throws Exception {
        someMetrics();

        mvc.perform(get("/api/kpis/technical").with(as("ADMIN"))).andExpect(status().isOk());
    }

    @Test
    void customerIsForbidden() throws Exception {
        mvc.perform(get("/api/kpis/technical").with(as("CUSTOMER"))).andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void withoutTokenIs401() throws Exception {
        mvc.perform(get("/api/kpis/technical")).andExpect(status().isUnauthorized());
    }
}
