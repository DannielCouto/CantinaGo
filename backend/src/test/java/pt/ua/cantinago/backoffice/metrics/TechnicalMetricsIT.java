package pt.ua.cantinago.backoffice.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * US11.4: the filter is registered in the real servlet chain, before Spring Security. The metrics are
 * shared by the whole context, so the assertions compare before and after.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"cantinago.mqtt.enabled=false", "cantinago.reservations.expiry-check=3600000",
            "cantinago.demo-password=" + TechnicalMetricsIT.PASSWORD})
@Testcontainers
class TechnicalMetricsIT {

    static final String PASSWORD = "metrics-it-pw";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @LocalServerPort
    private int port;

    @Autowired
    private TechnicalMetricsService service;

    private RestClient client() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(HttpStatusCode::isError, (req, res) -> { })
                .build();
    }

    private static EndpointStats route(TechnicalMetrics m, String method, String path) {
        return m.api().endpoints().stream()
                .filter(e -> e.method().equals(method) && e.path().equals(path))
                .findFirst()
                .orElse(new EndpointStats(method, path, 0, 0, null, null, null, null, null, null));
    }

    @Test
    void requestsAreCountedByRouteThroughTheRealFilter() {
        List<Map<String, Object>> stations = client().get().uri("/api/stations").retrieve()
                .body(new ParameterizedTypeReference<>() {});
        Object stationId = stations.getFirst().get("id");
        TechnicalMetrics before = service.metrics();

        client().get().uri("/api/stations/{id}/ebikes", stationId).retrieve().toBodilessEntity();
        client().get().uri("/api/stations/{id}/ebikes", stationId).retrieve().toBodilessEntity();
        client().get().uri("/api/kpis/technical").retrieve().toBodilessEntity();
        client().get().uri("/api/users").retrieve().toBodilessEntity();
        TechnicalMetrics after = service.metrics();

        assertThat(route(after, "GET", "/api/stations/{id}/ebikes").requests()
                - route(before, "GET", "/api/stations/{id}/ebikes").requests()).isEqualTo(2);
        assertThat(route(after, "GET", "outros").requests() - route(before, "GET", "outros").requests())
                .isEqualTo(1);
        assertThat(after.api().requests() - before.api().requests()).isEqualTo(3);
        assertThat(after.api().clientErrors() - before.api().clientErrors()).isEqualTo(1);
    }

    /** An unknown path reaches Spring's static resource fallback; it must not show up as a route of its own. */
    @Test
    void unknownPathOfASignedInUserCountsAsOutros() {
        Map<String, Object> login = client().post().uri("/api/auth/login")
                .body(Map.of("email", "marta@ua.test", "password", PASSWORD))
                .retrieve().body(new ParameterizedTypeReference<>() {});
        String token = (String) login.get("token");
        TechnicalMetrics before = service.metrics();

        client().get().uri("/api/nope").header("Authorization", "Bearer " + token).retrieve().toBodilessEntity();
        TechnicalMetrics after = service.metrics();

        assertThat(route(after, "GET", "outros").requests() - route(before, "GET", "outros").requests())
                .isEqualTo(1);
        assertThat(after.api().endpoints()).extracting(EndpointStats::path)
                .allMatch(p -> p.startsWith("/api/") || p.equals("outros"));
    }

    @Test
    void actuatorIsNotCounted() {
        long before = service.metrics().api().requests();

        client().get().uri("/actuator/health").retrieve().toBodilessEntity();

        assertThat(service.metrics().api().requests()).isEqualTo(before);
    }
}
