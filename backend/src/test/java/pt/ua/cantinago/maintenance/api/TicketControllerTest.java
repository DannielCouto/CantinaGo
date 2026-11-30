package pt.ua.cantinago.maintenance.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.maintenance.MaintenanceService;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.Ticket;
import pt.ua.cantinago.maintenance.domain.TicketSource;

@WebMvcTest(TicketController.class)
@Import({SecurityConfig.class, TicketControllerTest.FixedClock.class})
class TicketControllerTest {

    private static final Instant OPENED = Instant.parse("2026-11-24T10:00:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-11-24T15:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MaintenanceService maintenance;

    private static RequestPostProcessor as(String role, String subject) {
        return jwt().jwt(j -> j.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static Ticket ticket(Severity severity) {
        Ticket t = Ticket.open(12L, "EB-12", severity, "bateria", TicketSource.TELEMETRY, OPENED,
                Duration.ofHours(24), Duration.ofHours(4));
        ReflectionTestUtils.setField(t, "id", 1L);
        return t;
    }

    @Test
    void operatorOpensATicket() throws Exception {
        when(maintenance.open("EB-12", Severity.CRITICAL, "bateria", TicketSource.OPERATOR))
                .thenReturn(ticket(Severity.CRITICAL));

        mvc.perform(post("/api/tickets").with(as("OPERATOR", "2")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ebikeCode\":\"EB-12\",\"severity\":\"CRITICAL\",\"description\":\"bateria\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slaDeadline").value("2026-11-24T14:00:00Z"));
    }

    @Test
    void courierCannotOpenTicketsHere() throws Exception {
        mvc.perform(post("/api/tickets").with(as("COURIER", "6")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ebikeCode\":\"EB-12\",\"severity\":\"NORMAL\",\"description\":\"x\"}"))
                .andExpect(status().isForbidden());
        verify(maintenance, never()).open(anyString(), any(), anyString(), any());
    }

    /** US7.3: open tickets by deadline, with the overdue ones flagged (now 15:00, critical due 14:00). */
    @Test
    void openTicketsFlagTheOverdueOnes() throws Exception {
        when(maintenance.openTickets()).thenReturn(List.of(ticket(Severity.CRITICAL), ticket(Severity.NORMAL)));

        mvc.perform(get("/api/tickets").with(as("MANAGER", "1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].overdue").value(true))
                .andExpect(jsonPath("$[1].overdue").value(false));
    }

    @Test
    void operatorAssignsATechnician() throws Exception {
        Ticket t = ticket(Severity.CRITICAL);
        t.assign(3L);
        when(maintenance.assign(1L, 3L)).thenReturn(t);

        mvc.perform(put("/api/tickets/1/technician").with(as("OPERATOR", "2"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"technicianId\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.technicianId").value(3))
                .andExpect(jsonPath("$.status").value("ASSIGNED"));
    }

    /** US7.11: the technician's own tickets. */
    @Test
    void technicianSeesTheirTickets() throws Exception {
        Ticket t = ticket(Severity.CRITICAL);
        t.assign(3L);
        when(maintenance.assignedTo(3L)).thenReturn(List.of(t));

        mvc.perform(get("/api/tickets/mine").with(as("TECHNICIAN", "3")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ebikeCode").value("EB-12"));
    }

    @Test
    void technicianClosesWithTheIntervention() throws Exception {
        Ticket t = ticket(Severity.CRITICAL);
        t.assign(3L);
        t.close(3L, "troca de bateria", OPENED.plus(Duration.ofHours(5)));
        when(maintenance.close(1L, 3L, "troca de bateria")).thenReturn(t);

        mvc.perform(post("/api/tickets/1/close").with(as("TECHNICIAN", "3"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"intervention\":\"troca de bateria\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.repairMinutes").value(300))
                .andExpect(jsonPath("$.overdue").value(true));
    }

    /** The operator picks the technician by name. */
    @Test
    void operatorListsTechnicians() throws Exception {
        when(maintenance.technicians()).thenReturn(List.of(
                UserAccount.withId(3L, "João Pereira", "joao@ua.test", Set.of(Role.TECHNICIAN))));

        mvc.perform(get("/api/tickets/technicians").with(as("OPERATOR", "2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(3))
                .andExpect(jsonPath("$[0].name").value("João Pereira"))
                .andExpect(jsonPath("$[0].email").doesNotExist());
    }

    @Test
    void closingNeedsAnIntervention() throws Exception {
        mvc.perform(post("/api/tickets/1/close").with(as("TECHNICIAN", "3"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"intervention\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
