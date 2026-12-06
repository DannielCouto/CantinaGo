package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

/** SCRUM-1131 (US8.4): the public GBFS feed, read with no login, as another application would. */
public class GbfsSteps {

    @Autowired
    private Api api;

    @Autowired
    private JdbcTemplate jdbc;

    private Map<String, Object> document;

    @Quando("uma aplicação externa lê o ficheiro {string}")
    public void reads(String file) {
        ResponseEntity<Map<String, Object>> res = api.client().get().uri("/api/gbfs/" + file).retrieve()
                .toEntity(Api.MAP);
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        document = res.getBody();
    }

    @Entao("recebe um documento GBFS da versão {string}")
    public void version(String version) {
        assertThat(document).containsEntry("version", version).containsKeys("last_updated", "ttl", "data");
    }

    @SuppressWarnings("unchecked")
    @E("o documento lista os ficheiros {string}")
    public void lists(String files) {
        List<Map<String, Object>> feeds = (List<Map<String, Object>>) data().get("feeds");
        List<String> names = feeds.stream().map(f -> (String) f.get("name")).toList();
        assertThat(names).containsAll(Arrays.stream(files.split(",\\s*")).toList());
        assertThat(feeds).allSatisfy(f -> assertThat((String) f.get("url")).startsWith("http").endsWith(".json"));
    }

    /** BR1: available and with at least the minimum battery. */
    @Entao("a {string} mostra as e-bikes alugáveis, {word} {word} a {string}")
    public void rentable(String station, String with, String countsOrNot, String code) {
        boolean counted = "contando".equals(with);
        int others = jdbc.queryForObject("""
                SELECT count(*) FROM ebikes b JOIN stations s ON s.id = b.station_id
                WHERE s.name = ? AND b.code <> ? AND b.status = 'AVAILABLE'
                  AND b.battery >= (SELECT min_battery FROM usage_rules WHERE id = 1)""", Integer.class, station, code);
        assertThat(((Number) status(station).get("num_vehicles_available")).intValue())
                .isEqualTo(others + (counted ? 1 : 0));
    }

    @Entao("a {string} aparece com {int} lugares livres e sem aceitar devoluções")
    public void full(String station, int docks) {
        Map<String, Object> s = status(station);
        assertThat(((Number) s.get("num_docks_available")).intValue()).isEqualTo(docks);
        assertThat(s).containsEntry("is_returning", false);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> data() {
        return (Map<String, Object>) document.get("data");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> status(String station) {
        String id = String.valueOf(jdbc.queryForObject("SELECT id FROM stations WHERE name = ?", Long.class, station));
        return ((List<Map<String, Object>>) data().get("stations")).stream()
                .filter(s -> id.equals(s.get("station_id")))
                .findFirst()
                .orElseThrow(() -> new AssertionError(station + " is not in station_status"));
    }
}
