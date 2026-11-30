package pt.ua.cantinago.maintenance;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;
import pt.ua.cantinago.fleet.BikeRef;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.Ticket;
import pt.ua.cantinago.maintenance.domain.TicketRepository;
import pt.ua.cantinago.maintenance.domain.TicketSource;
import pt.ua.cantinago.maintenance.domain.TicketStatus;

/** Maintenance tickets with SLA (US7.10, US7.11, US7.12; BR9, BR12). */
@Service
public class MaintenanceService {

    private final TicketRepository tickets;
    private final FleetService fleet;
    private final AccountService accounts;
    private final UsageRulesService rules;
    private final Clock clock;

    public MaintenanceService(TicketRepository tickets, FleetService fleet, AccountService accounts,
            UsageRulesService rules, Clock clock) {
        this.tickets = tickets;
        this.fleet = fleet;
        this.accounts = accounts;
        this.rules = rules;
        this.clock = clock;
    }

    /** US7.10: the operator opens a ticket. A bike has at most one open ticket. */
    @Transactional
    public Ticket open(String ebikeCode, Severity severity, String description, TicketSource source) {
        return report(ebikeCode, severity, description, source)
                .orElseThrow(() -> new TicketAlreadyOpenException(ebikeCode));
    }

    /**
     * Opens a ticket unless the bike already has one (a courier report or a repeated telemetry
     * event is then covered by it). The bike leaves service either way.
     */
    @Transactional
    public Optional<Ticket> report(String ebikeCode, Severity severity, String description, TicketSource source) {
        BikeRef bike = fleet.withdrawForMaintenance(ebikeCode);
        if (tickets.findOpenByEbikeId(bike.id()).isPresent()) {
            return Optional.empty();
        }
        UsageRules r = rules.current();
        return Optional.of(tickets.save(Ticket.open(bike.id(), bike.code(), severity, description, source,
                clock.instant(), Duration.ofHours(r.slaNormalHours()), Duration.ofHours(r.slaCriticalHours()))));
    }

    /** BR12: a fault event from the telemetry. */
    @Transactional
    public Optional<Ticket> reportTelemetryFault(String ebikeCode, String fault) {
        return report(ebikeCode, Severity.ofFault(fault), "Telemetria: " + fault, TicketSource.TELEMETRY);
    }

    @Transactional
    public Ticket assign(long ticketId, long technicianId) {
        accounts.findById(technicianId)
                .filter(u -> u.hasRole(Role.TECHNICIAN))
                .orElseThrow(() -> new NotATechnicianException(technicianId));
        Ticket t = find(ticketId);
        t.assign(technicianId);
        return t;
    }

    /** US7.11: the assigned technician closes the ticket; the bike is back in service. */
    @Transactional
    public Ticket close(long ticketId, long technicianId, String intervention) {
        Ticket t = find(ticketId);
        t.close(technicianId, intervention, clock.instant());
        fleet.restoreToService(t.getEbikeId());
        return t;
    }

    /** US7.3: open tickets, most urgent first. */
    @Transactional(readOnly = true)
    public List<Ticket> openTickets() {
        return tickets.findByStatusNotOrderBySlaDeadline(TicketStatus.CLOSED);
    }

    /** US7.11: the technician's tickets, ordered by deadline. */
    @Transactional(readOnly = true)
    public List<Ticket> assignedTo(long technicianId) {
        return tickets.findByTechnicianIdAndStatusOrderBySlaDeadline(technicianId, TicketStatus.ASSIGNED);
    }

    /** Who the operator can assign tickets to. */
    @Transactional(readOnly = true)
    public List<UserAccount> technicians() {
        return accounts.usersWithRole(Role.TECHNICIAN);
    }

    private Ticket find(long id) {
        return tickets.findById(id).orElseThrow(() -> new TicketNotFoundException(id));
    }
}
