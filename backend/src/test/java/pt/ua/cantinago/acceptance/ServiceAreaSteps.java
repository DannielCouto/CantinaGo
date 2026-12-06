package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** SCRUM-53 (US8.3): the manager moves the service area (BR10). */
public class ServiceAreaSteps {

    private static final Map<String, String> MANAGERS = Map.of("Marta", "marta@ua.test");

    @Autowired
    private Api api;

    @Autowired
    private JdbcTemplate jdbc;

    private int status;

    /** {word}, not {double}: with "# language: pt" Cucumber would read "1.0" as ten. */
    @Dado("que a gestora {string} definiu a área de serviço com centro no {string} e raio de {word} km")
    public void managerSetArea(String manager, String building, String radius) {
        triesToSetArea(MANAGERS.get(manager), building, radius);
        assertThat(status).isEqualTo(200);
    }

    @Quando("{string} tenta definir a área de serviço com centro no {string} e raio de {word} km")
    public void triesToSetArea(String email, String building, String radius) {
        Map<String, Object> b = jdbc.queryForMap("SELECT latitude, longitude FROM buildings WHERE name = ?", building);
        api.login(email);
        status = api.asCurrent(api.client().put().uri("/api/rules/orders/service-area")
                        .body(Map.of("radiusKm", new BigDecimal(radius), "latitude", b.get("latitude"),
                                "longitude", b.get("longitude"))))
                .retrieve().toEntity(String.class).getStatusCode().value();
    }

    @Entao("a alteração da área é recusada com o estado {int}")
    public void refused(int expected) {
        assertThat(status).isEqualTo(expected);
    }

    @E("a área de serviço continua com centro no {string} e raio de {word} km")
    public void areaIs(String building, String radius) {
        Map<String, Object> b = jdbc.queryForMap("SELECT latitude, longitude FROM buildings WHERE name = ?", building);
        Map<String, Object> rules = api.asCurrent(api.client().get().uri("/api/rules/orders")).retrieve().body(Api.MAP);
        assertThat(((Number) rules.get("campusLatitude")).doubleValue()).isEqualTo(((Number) b.get("latitude")).doubleValue());
        assertThat(((Number) rules.get("campusLongitude")).doubleValue())
                .isEqualTo(((Number) b.get("longitude")).doubleValue());
        assertThat(new BigDecimal(rules.get("serviceRadiusKm").toString())).isEqualByComparingTo(radius);
    }
}
