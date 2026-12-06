package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

public class FleetAdminSteps {

    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {};
    private static final Map<String, String> TYPES = Map.of("normal", "NORMAL", "carga", "CARGO");

    @Autowired
    private Api api;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestClock clock;

    private List<Map<String, Object>> listed;

    @Quando("regista a e-bike {string} do tipo {string} na estação {string}")
    public void registers(String code, String type, String station) {
        long stationId = jdbc.queryForObject("SELECT id FROM stations WHERE name = ?", Long.class, station);
        post("/api/ebikes", Map.of("code", code, "type", TYPES.get(type), "stationId", stationId));
    }

    @Quando("desativa a e-bike {string}")
    public void deactivates(String code) {
        post("/api/ebikes/" + code + "/deactivate", null);
    }

    @Quando("ativa a e-bike {string}")
    public void activates(String code) {
        post("/api/ebikes/" + code + "/activate", null);
    }

    @Quando("retira a e-bike {string}")
    public void retires(String code) {
        post("/api/ebikes/" + code + "/retire", null);
    }

    @Quando("consulta a frota")
    public void listsFleet() {
        listed = api.asCurrent(api.client().get().uri("/api/ebikes")).retrieve().body(LIST);
    }

    @Quando("consulta os tickets abertos")
    public void listsTickets() {
        listed = api.asCurrent(api.client().get().uri("/api/tickets")).retrieve().body(LIST);
    }

    @Dado("passam {int} horas")
    public void hoursPass(int hours) {
        clock.advance(Duration.ofHours(hours));
    }

    @Entao("vê a e-bike {string} em {string} na estação {string} com {int} % de bateria")
    public void seesBike(String code, String status, String station, int battery) {
        Map<String, Object> bike = listed.stream().filter(b -> code.equals(b.get("code"))).findFirst().orElseThrow();
        assertThat(bike.get("status")).isEqualTo(FleetSteps.STATUS.get(status).name());
        assertThat(bike.get("stationName")).isEqualTo(station);
        assertThat(bike.get("battery")).isEqualTo(battery);
    }

    @Entao("o ticket da e-bike {string} aparece com o SLA ultrapassado")
    public void ticketOverdue(String code) {
        Map<String, Object> t = listed.stream().filter(x -> code.equals(x.get("ebikeCode"))).findFirst().orElseThrow();
        assertThat(t.get("overdue")).isEqualTo(true);
    }

    @Entao("a resposta mostra a e-bike {string} em {string} na sua estação")
    public void responseShowsBike(String code, String status) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        String station = jdbc.queryForObject(
                "SELECT s.name FROM ebikes b JOIN stations s ON s.id = b.station_id WHERE b.code = ?", String.class, code);
        assertThat(api.lastBody())
                .containsEntry("code", code)
                .containsEntry("status", FleetSteps.STATUS.get(status).name())
                .containsEntry("stationName", station);
    }

    @Entao("o pedido é aceite com o estado {int}")
    public void acceptedWith(int status) {
        assertThat(api.lastStatus().value()).isEqualTo(status);
    }

    /** SCRUM-1130 (US7.13) */
    @Quando("move a e-bike {string} para a estação {string}")
    public void moves(String code, String station) {
        long stationId = jdbc.queryForObject("SELECT id FROM stations WHERE name = ?", Long.class, station);
        post("/api/ebikes/" + code + "/moves", Map.of("toStationId", stationId));
    }

    @Quando("move para a estação {string} uma e-bike disponível de outra estação")
    public void movesAnyTo(String station) {
        String code = jdbc.queryForObject("SELECT b.code FROM ebikes b JOIN stations s ON s.id = b.station_id"
                + " WHERE s.name <> ? AND b.status = 'AVAILABLE' ORDER BY b.code LIMIT 1", String.class, station);
        moves(code, station);
    }

    @Entao("a e-bike {string} está na estação {string} e continua {string}")
    public void isAt(String code, String station, String status) {
        Map<String, Object> bike = jdbc.queryForMap(
                "SELECT s.name, b.status FROM ebikes b JOIN stations s ON s.id = b.station_id WHERE b.code = ?", code);
        assertThat(bike).containsEntry("name", station).containsEntry("status", FleetSteps.STATUS.get(status).name());
    }

    @Entao("o registo de redistribuições mostra a e-bike {string} da {string} para a {string}")
    public void logShows(String code, String from, String to) {
        List<Map<String, Object>> log = api.asCurrent(api.client().get().uri("/api/ebikes/moves")).retrieve().body(LIST);
        assertThat(log).isNotEmpty();
        assertThat(log.get(0)).containsEntry("ebikeCode", code).containsEntry("from", from).containsEntry("to", to);
    }

    private void post(String uri, Object body) {
        var spec = api.client().post().uri(uri);
        if (body != null) {
            spec.body(body);
        }
        ResponseEntity<Map<String, Object>> res = api.asCurrent(spec).retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }
}
