package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;

/** US5.2: the courier's weekly free time, through the API. */
public class FreeTimeSteps {

    private static final Map<String, String> PEOPLE = Map.of("Tiago", "tiago@ua.test", "Estafeta 2", "estafeta2@ua.test");
    private static final Map<String, String> DAYS = Map.of("segunda-feira", "MONDAY", "terça-feira", "TUESDAY",
            "quarta-feira", "WEDNESDAY", "quinta-feira", "THURSDAY", "sexta-feira", "FRIDAY", "sábado", "SATURDAY",
            "domingo", "SUNDAY");
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {};

    @Autowired
    private Api api;

    @Quando("o estafeta {string} indica os tempos livres:")
    public void sets(String courier, List<Map<String, String>> rows) {
        api.login(PEOPLE.get(courier));
        List<Map<String, String>> slots = rows.stream()
                .map(r -> Map.of("day", DAYS.get(r.get("dia")), "start", r.get("início"), "end", r.get("fim")))
                .toList();
        ResponseEntity<String> res = api.asCurrent(api.client().put().uri("/api/couriers/me/free-time")
                .body(Map.of("slots", slots))).retrieve().toEntity(String.class);
        api.remember(res.getStatusCode(), null);
    }

    @Dado("que o estafeta {string} indicou os tempos livres:")
    public void hasSet(String courier, List<Map<String, String>> rows) {
        sets(courier, rows);
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @Entao("os tempos livres do estafeta {string} são:")
    public void are(String courier, List<Map<String, String>> rows) {
        api.login(PEOPLE.get(courier));
        List<Map<String, Object>> week = api.asCurrent(api.client().get().uri("/api/couriers/me/free-time"))
                .retrieve().body(LIST);
        List<Map<String, Object>> expected = rows.stream()
                .map(r -> Map.<String, Object>of("day", DAYS.get(r.get("dia")), "start", r.get("início"), "end", r.get("fim")))
                .toList();
        assertThat(week).containsExactlyElementsOf(expected);
    }
}
