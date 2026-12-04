package pt.ua.cantinago.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;
import pt.ua.cantinago.fleet.BikeRef;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.Ticket;
import pt.ua.cantinago.maintenance.domain.TicketRepository;
import pt.ua.cantinago.maintenance.domain.TicketSource;
import pt.ua.cantinago.maintenance.domain.TicketStatus;

class MaintenanceServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-24T11:40:00Z");
    private static final BikeRef EB12 = new BikeRef(12L, "EB-12", EBikeType.NORMAL, 3L);

    private final TicketRepository tickets = mock(TicketRepository.class);
    private final FleetService fleet = mock(FleetService.class);
    private final AccountService accounts = mock(AccountService.class);
    private final UsageRulesService rules = mock(UsageRulesService.class);
    private MaintenanceService maintenance;

    @BeforeEach
    void setUp() {
        maintenance = new MaintenanceService(tickets, fleet, accounts, rules, Clock.fixed(NOW, ZoneOffset.UTC));
        when(rules.current()).thenReturn(
                new UsageRules(120, 20, 15, new BigDecimal("10.00"), 15, new BigDecimal("0.50"), true, 24, 4));
        when(fleet.withdrawForMaintenance("EB-12")).thenReturn(EB12);
        when(tickets.findOpenByEbikeId(12L)).thenReturn(Optional.empty());
        when(tickets.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(accounts.findById(3L)).thenReturn(Optional.of(
                UserAccount.withId(3L, "João Pereira", "joao@ua.test", Set.of(Role.TECHNICIAN))));
        when(accounts.findById(6L)).thenReturn(Optional.of(
                UserAccount.withId(6L, "Tiago Almeida", "tiago@ua.test", Set.of(Role.COURIER))));
    }

    /** US7.10: opening a ticket takes the bike out of service, with the BR9 deadline. */
    @Test
    void openingATicketSendsTheBikeToMaintenance() {
        Ticket t = maintenance.open("EB-12", Severity.CRITICAL, "bateria", TicketSource.OPERATOR);

        verify(fleet).withdrawForMaintenance("EB-12");
        assertThat(t.getEbikeId()).isEqualTo(12L);
        assertThat(t.getSlaDeadline()).isEqualTo(NOW.plus(Duration.ofHours(4)));
        assertThat(t.getStatus()).isEqualTo(TicketStatus.OPEN);
    }

    @Test
    void aBikeHasAtMostOneOpenTicket() {
        when(tickets.findOpenByEbikeId(12L)).thenReturn(Optional.of(ticket(Severity.NORMAL)));

        assertThatThrownBy(() -> maintenance.open("EB-12", Severity.NORMAL, "x", TicketSource.OPERATOR))
                .isInstanceOf(TicketAlreadyOpenException.class);
    }

    /** BR12 / C6: a battery fault from the telemetry opens a critical ticket. */
    @Test
    void br12TelemetryFaultOpensACriticalTicket() {
        Optional<Ticket> t = maintenance.reportTelemetryFault("EB-12", "battery");

        assertThat(t).get().extracting(Ticket::getSeverity).isEqualTo(Severity.CRITICAL);
        assertThat(t.get().getSource()).isEqualTo(TicketSource.TELEMETRY);
        verify(fleet).withdrawForMaintenance("EB-12");
    }

    /** The simulator may repeat the event; the open ticket already covers it. */
    @Test
    void repeatedTelemetryFaultDoesNotOpenASecondTicket() {
        when(tickets.findOpenByEbikeId(12L)).thenReturn(Optional.of(ticket(Severity.CRITICAL)));

        assertThat(maintenance.reportTelemetryFault("EB-12", "battery")).isEmpty();
    }

    @Test
    void assignToATechnician() {
        Ticket t = ticket(Severity.CRITICAL);
        when(tickets.findById(1L)).thenReturn(Optional.of(t));

        maintenance.assign(1L, 3L);

        assertThat(t.getTechnicianId()).isEqualTo(3L);
    }

    @Test
    void cannotAssignToSomeoneWhoIsNotATechnician() {
        when(tickets.findById(1L)).thenReturn(Optional.of(ticket(Severity.CRITICAL)));

        assertThatThrownBy(() -> maintenance.assign(1L, 6L)).isInstanceOf(NotATechnicianException.class);
    }

    /** US7.11: closing puts the bike back in service. */
    @Test
    void closingRestoresTheBike() {
        Ticket t = ticket(Severity.CRITICAL);
        t.assign(3L);
        when(tickets.findById(1L)).thenReturn(Optional.of(t));

        maintenance.close(1L, 3L, "troca de bateria");

        assertThat(t.getStatus()).isEqualTo(TicketStatus.CLOSED);
        verify(fleet).restoreToService(12L);
    }

    @Test
    void anotherTechnicianCannotClose() {
        Ticket t = ticket(Severity.CRITICAL);
        t.assign(3L);
        when(tickets.findById(1L)).thenReturn(Optional.of(t));

        assertThatThrownBy(() -> maintenance.close(1L, 4L, "x")).isInstanceOf(RuntimeException.class);
        verify(fleet, never()).restoreToService(anyLong());
    }

    @Test
    void unknownTicketIs404() {
        when(tickets.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> maintenance.close(9L, 3L, "x")).isInstanceOf(TicketNotFoundException.class);
        verify(fleet, never()).withdrawForMaintenance(anyString());
    }

    @Test
    void techniciansComeFromTheAccounts() {
        UserAccount joao = UserAccount.withId(3L, "João Pereira", "joao@ua.test", Set.of(Role.TECHNICIAN));
        when(accounts.usersWithRole(Role.TECHNICIAN)).thenReturn(java.util.List.of(joao));

        assertThat(maintenance.technicians()).containsExactly(joao);
    }

    private static Ticket ticket(Severity severity) {
        Ticket t = Ticket.open(12L, "EB-12", severity, "bateria", TicketSource.OPERATOR, NOW, Duration.ofHours(24),
                Duration.ofHours(4));
        ReflectionTestUtils.setField(t, "id", 1L);
        return t;
    }
}
