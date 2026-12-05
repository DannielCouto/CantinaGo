package pt.ua.cantinago.backoffice.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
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
import pt.ua.cantinago.backoffice.DailyCount;
import pt.ua.cantinago.backoffice.FutureMonthException;
import pt.ua.cantinago.backoffice.KpiService;
import pt.ua.cantinago.backoffice.Kpis;
import pt.ua.cantinago.backoffice.LateTicket;

/** US11.1 and US11.3: only the service manager reads the indicators (US1.5). */
@WebMvcTest(KpiController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class KpiControllerTest {

    private static final Instant FROM = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-20T18:00:00Z");
    private static final Kpis DECEMBER = new Kpis(YearMonth.of(2026, 12), FROM, TO,
            new Kpis.Service(42, 18.5, 50, 3, 0.06),
            new Kpis.Fleet(20, 17, 0.85, 0.12, 61, List.of(new DailyCount(LocalDate.of(2026, 12, 1), 4)),
                    9, 8, 8 / 9.0, 190.0, 300L,
                    List.of(new LateTicket(7, "EB-12", "CRITICAL", FROM, FROM.plusSeconds(14_400),
                            FROM.plusSeconds(18_000)))));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private KpiService kpis;

    @MockitoBean
    private pt.ua.cantinago.backoffice.CourierCoverageService coverage;

    private static SimpleGrantedAuthority role(String name) {
        return new SimpleGrantedAuthority("ROLE_" + name);
    }

    @Test
    void managerGetsTheKpis() throws Exception {
        when(kpis.kpis(YearMonth.of(2026, 12))).thenReturn(DECEMBER);

        mvc.perform(get("/api/kpis").param("month", "2026-12").with(jwt().authorities(role("MANAGER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-12"))
                .andExpect(jsonPath("$.from").value("2026-12-01T00:00:00Z"))
                .andExpect(jsonPath("$.service.deliveries").value(42))
                .andExpect(jsonPath("$.service.cancellationRate").value(0.06))
                .andExpect(jsonPath("$.fleet.availabilityNow").value(0.85))
                .andExpect(jsonPath("$.fleet.rentalsPerDay[0].date").value("2026-12-01"))
                .andExpect(jsonPath("$.fleet.rentalsPerDay[0].count").value(4))
                .andExpect(jsonPath("$.fleet.lateTickets[0].ebikeCode").value("EB-12"))
                .andExpect(jsonPath("$.fleet.lateTickets[0].severity").value("CRITICAL"));
    }

    @Test
    void withoutMonthUsesTheCurrentOne() throws Exception {
        when(kpis.kpis(null)).thenReturn(DECEMBER);

        mvc.perform(get("/api/kpis").with(jwt().authorities(role("MANAGER"))))
                .andExpect(status().isOk());
        verify(kpis).kpis(null);
    }

    @Test
    void otherRolesAreForbidden() throws Exception {
        mvc.perform(get("/api/kpis").with(jwt().authorities(role("OPERATOR"))))
                .andExpect(status().isForbidden());
        verify(kpis, never()).kpis(any());
    }

    @Test
    void anonymousIsUnauthorized() throws Exception {
        mvc.perform(get("/api/kpis")).andExpect(status().isUnauthorized());
    }

    @Test
    void badMonthIsBadRequest() throws Exception {
        mvc.perform(get("/api/kpis").param("month", "dezembro").with(jwt().authorities(role("MANAGER"))))
                .andExpect(status().isBadRequest());
        verify(kpis, never()).kpis(any());
    }

    @Test
    void futureMonthIsBadRequest() throws Exception {
        when(kpis.kpis(YearMonth.of(2027, 1))).thenThrow(new FutureMonthException(YearMonth.of(2027, 1)));

        mvc.perform(get("/api/kpis").param("month", "2027-01").with(jwt().authorities(role("MANAGER"))))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Month 2027-01 is in the future"));
    }

    // --- SCRUM-46 (US5.3) ---

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"MANAGER", "ADMIN"})
    void managerAndAdminSeeTheCouriersPerHour(String who) throws Exception {
        when(coverage.current()).thenReturn(pt.ua.cantinago.backoffice.CourierCoverage.of(java.util.List.of(
                new pt.ua.cantinago.backoffice.CourierSlot(6L, java.time.DayOfWeek.MONDAY,
                        java.time.LocalTime.of(12, 0), java.time.LocalTime.of(14, 0))), 2));

        mvc.perform(get("/api/kpis/couriers-per-hour").with(jwt().authorities(role(who))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minimum").value(2))
                .andExpect(jsonPath("$.hours[0]").value(8))
                .andExpect(jsonPath("$.days[0].day").value("MONDAY"))
                .andExpect(jsonPath("$.days[0].counts[4]").value(1))
                .andExpect(jsonPath("$.days[0].counts[0]").value(0));
    }

    @Test
    void aCourierCannotSeeTheCouriersPerHour() throws Exception {
        mvc.perform(get("/api/kpis/couriers-per-hour").with(jwt().authorities(role("COURIER"))))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(coverage);
    }
}
