package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.Before;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.cantinago.backoffice.KpiTestData;
import pt.ua.cantinago.fleet.domain.EBikeRepository;
import pt.ua.cantinago.maintenance.domain.Severity;
import pt.ua.cantinago.maintenance.domain.TicketRepository;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.rentals.domain.RentalRepository;

/** US11.1 and US11.3: the service manager's indicators. ScenarioReset removes the stored rows. */
public class KpiSteps {

    private static final Map<String, OrderStatus> STATUS = Map.of(
            "entregue", OrderStatus.DELIVERED, "cancelado", OrderStatus.CANCELLED, "pago", OrderStatus.PAID);
    private static final Map<String, Severity> SEVERITY = Map.of("normal", Severity.NORMAL, "crítico", Severity.CRITICAL);
    private static final Instant IN_DECEMBER = Instant.parse("2026-12-02T09:00:00Z");

    @Autowired
    private Api api;

    @Autowired
    private TestClock clock;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrderRepository orders;

    @Autowired
    private RentalRepository rentals;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private EBikeRepository ebikes;

    private KpiTestData data;

    @Before
    public void setUp() {
        data = new KpiTestData(jdbc, orders, rentals, tickets, ebikes);
    }

    private static Instant at(String iso) {
        return iso == null || iso.isBlank() ? null : Instant.parse(iso);
    }

    @Dado("que hoje é {string}")
    public void today(String iso) {
        clock.setTo(Instant.parse(iso));
    }

    @Dado("que em dezembro houve os pedidos:")
    public void orders(List<Map<String, String>> rows) {
        for (Map<String, String> row : rows) {
            data.order(STATUS.get(row.get("estado")), IN_DECEMBER, at(row.get("pronto")), at(row.get("entregue")));
        }
    }

    @Dado("que em dezembro foram fechados os tickets:")
    public void tickets(List<Map<String, String>> rows) {
        for (Map<String, String> row : rows) {
            data.closedTicket(row.get("e-bike"), SEVERITY.get(row.get("gravidade")), at(row.get("aberto")),
                    at(row.get("fechado")));
        }
    }

    @Dado("que em dezembro houve os usos:")
    public void rentals(List<Map<String, String>> rows) {
        for (Map<String, String> row : rows) {
            data.rental(row.get("e-bike"), at(row.get("início")), at(row.get("fim")));
        }
    }

    @Quando("consulta os indicadores de {string}")
    public void readsKpis(String month) {
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().get().uri("/api/kpis?month=" + month))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> block(String name) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        return (Map<String, Object>) api.lastBody().get(name);
    }

    @Entao("vê {int} entregas com um tempo médio de {int} minutos")
    public void deliveries(int count, int minutes) {
        Map<String, Object> service = block("service");
        assertThat(((Number) service.get("deliveries")).intValue()).isEqualTo(count);
        assertThat(((Number) service.get("averageDeliveryMinutes")).doubleValue()).isEqualTo(minutes);
    }

    @E("vê uma taxa de cancelamento de {int} %")
    public void cancellationRate(int percent) {
        assertThat(((Number) block("service").get("cancellationRate")).doubleValue()).isEqualTo(percent / 100.0);
    }

    @Entao("a consulta dos indicadores é recusada por falta de permissão")
    public void forbidden() {
        assertThat(api.lastStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Entao("o cumprimento do SLA é de {int} %")
    public void slaCompliance(int percent) {
        assertThat(((Number) block("fleet").get("slaCompliance")).doubleValue()).isEqualTo(percent / 100.0);
    }

    @SuppressWarnings("unchecked")
    @E("o ticket da e-bike {string} aparece fora do SLA")
    public void lateTicket(String code) {
        List<Map<String, Object>> late = (List<Map<String, Object>>) block("fleet").get("lateTickets");
        assertThat(late).extracting(t -> t.get("ebikeCode")).containsExactly(code);
    }

    @Entao("vê {int} usos no mês")
    public void rentalCount(int count) {
        assertThat(((Number) block("fleet").get("rentals")).intValue()).isEqualTo(count);
    }

    @SuppressWarnings("unchecked")
    @E("no dia {string} houve {int} usos")
    public void rentalsOn(String date, int count) {
        List<Map<String, Object>> perDay = (List<Map<String, Object>>) block("fleet").get("rentalsPerDay");
        assertThat(perDay).filteredOn(d -> date.equals(d.get("date")))
                .extracting(d -> ((Number) d.get("count")).intValue()).containsExactly(count);
    }
}
