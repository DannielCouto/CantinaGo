package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;
import pt.ua.cantinago.fleet.domain.EBikeRepository;
import pt.ua.cantinago.maintenance.MaintenanceService;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.Ticket;
import pt.ua.cantinago.maintenance.domain.TicketRepository;
import pt.ua.cantinago.maintenance.domain.TicketSource;

public class MaintenanceSteps {

    private static final Map<String, Severity> SEVERITY = Map.of("normal", Severity.NORMAL, "crítico", Severity.CRITICAL);
    private static final Map<String, String> STAFF = Map.of(
            "Sofia", "sofia@ua.test",
            "João", "joao@ua.test",
            "Técnico 2", "tecnico2@ua.test");

    @Autowired
    private Api api;

    @Autowired
    private TestClock clock;

    @Autowired
    private MaintenanceService maintenance;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private EBikeRepository ebikes;

    @Autowired
    private UserAccountRepository users;

    private Instant openedAt;
    private Long ticketId;

    @Quando("a operadora abre um ticket {string} às {int}:{int} para a e-bike {string}")
    public void operatorOpens(String severity, int hour, int minute, String code) {
        openedAt = LocalDate.now(ZoneOffset.UTC).atTime(LocalTime.of(hour, minute)).toInstant(ZoneOffset.UTC);
        clock.setTo(openedAt);
        api.login(STAFF.get("Sofia"));
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post().uri("/api/tickets")
                        .body(Map.of("ebikeCode", code, "severity", SEVERITY.get(severity), "description", "teste")))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
        assertThat(res.getStatusCode().value()).isEqualTo(201);
    }

    @Entao("o prazo do ticket é {int}:{int} do dia seguinte")
    public void deadlineNextDay(int hour, int minute) {
        assertThat(deadline()).isEqualTo(at(hour, minute).plus(Duration.ofDays(1)));
    }

    @Entao("o prazo do ticket é {int}:{int}")
    public void deadlineSameDay(int hour, int minute) {
        assertThat(deadline()).isEqualTo(at(hour, minute));
    }

    @Dado("que a e-bike {string} está em {string} com um ticket atribuído ao técnico {string}")
    public void inMaintenanceAssignedTo(String code, String status, String technician) {
        assertThat(status).isEqualTo("manutenção");
        Ticket t = maintenance.open(code, Severity.CRITICAL, "bateria", TicketSource.OPERATOR);
        maintenance.assign(t.getId(), users.findByEmailIgnoreCase(STAFF.get(technician)).orElseThrow().getId());
        ticketId = t.getId();
        clock.advance(Duration.ofHours(2));
    }

    @Quando("o técnico {string} fecha o ticket com a intervenção {string}")
    public void technicianCloses(String technician, String intervention) {
        api.login(STAFF.get(technician));
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post()
                        .uri("/api/tickets/{id}/close", ticketId).body(Map.of("intervention", intervention)))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @E("o tempo de reparação é registado")
    public void repairTimeRecorded() {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        assertThat(api.lastBody().get("repairMinutes")).isEqualTo(120);
        assertThat(tickets.findById(ticketId).orElseThrow().repairTime()).isEqualTo(Duration.ofHours(2));
    }

    @E("é aberto um ticket de manutenção {string} para a e-bike {string}")
    public void ticketOpened(String severity, String code) {
        long id = ebikes.findByCode(code).orElseThrow().getId();
        assertThat(tickets.findOpenByEbikeId(id)).get().extracting(Ticket::getSeverity)
                .isEqualTo(SEVERITY.get(severity));
    }

    private Instant deadline() {
        return Instant.parse((String) api.lastBody().get("slaDeadline"));
    }

    private Instant at(int hour, int minute) {
        return openedAt.atZone(ZoneOffset.UTC).toLocalDate().atTime(hour, minute).toInstant(ZoneOffset.UTC);
    }
}
