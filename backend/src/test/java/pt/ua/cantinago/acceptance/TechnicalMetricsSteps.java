package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.awaitility.Awaitility.await;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import pt.ua.cantinago.backoffice.metrics.TechnicalMetricsService;
import pt.ua.cantinago.telemetry.MqttTelemetryAdapter;

/**
 * US11.4: the technical metrics. They are shared by every scenario since the context started, so the
 * scenarios compare the metrics before and after what they do.
 */
public class TechnicalMetricsSteps {

    @Autowired
    private Api api;

    @Autowired
    private TestClock clock;

    @Autowired
    private MqttTelemetryAdapter adapter;

    @Autowired
    private TechnicalMetricsService metrics;

    private Map<String, Object> before;

    @Dado("que as métricas técnicas foram consultadas")
    public void metricsWereRead() {
        metricsAreRead();
        assertThat(api.lastStatus().value()).isEqualTo(200);
        before = api.lastBody();
    }

    @Quando("as métricas técnicas são consultadas")
    public void metricsAreRead() {
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().get().uri("/api/kpis/technical"))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @Quando("as e-bikes de uma estação são consultadas {int} vezes")
    public void stationBikesAreRead(int times) {
        List<Map<String, Object>> stations = api.client().get().uri("/api/stations").retrieve()
                .body(new ParameterizedTypeReference<>() {});
        Object id = stations.getFirst().get("id");
        for (int i = 0; i < times; i++) {
            api.client().get().uri("/api/stations/{id}/ebikes", id).retrieve().toBodilessEntity();
        }
    }

    @Quando("o simulador envia para a e-bike {string} uma leitura feita há {int} segundos")
    public void simulatorSendsLateReading(String code, int seconds) throws MqttException {
        await().atMost(Duration.ofSeconds(10)).until(adapter::isConnected);
        long readings = metrics.metrics().telemetry().readings();
        String payload = "{\"code\":\"%s\",\"battery\":80,\"locked\":true,\"timestamp\":\"%s\"}"
                .formatted(code, clock.instant().minusSeconds(seconds));
        MqttClient publisher = new MqttClient(
                CucumberSpringConfiguration.brokerUrl(), "test-" + UUID.randomUUID(), new MemoryPersistence());
        publisher.connect();
        publisher.publish("cantinago/telemetry/" + code, payload.getBytes(StandardCharsets.UTF_8), 1, false);
        publisher.disconnect();
        publisher.close();
        await().atMost(Duration.ofSeconds(5)).until(() -> metrics.metrics().telemetry().readings() > readings);
    }

    @Entao("a rota {string} tem mais {int} pedidos, com p95 e alvo de {int} ms")
    public void routeHasMoreRequests(String route, int more, int sloMs) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        Map<String, Object> now = endpoint(api.lastBody(), route);
        assertThat(number(now, "requests") - number(endpoint(before, route), "requests")).isEqualTo(more);
        assertThat(now.get("p95Ms")).isNotNull();
        assertThat(number(now, "sloMs")).isEqualTo(sloMs);
    }

    @Entao("as métricas técnicas mostram desde quando contam")
    public void metricsShowSince() {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        assertThat(api.lastBody()).containsKeys("since", "at", "api", "telemetry");
        assertThat(api.lastBody().get("since")).isNotNull();
    }

    /** The total delay (mean × readings) grew by exactly that reading's delay: TestClock does not tick. */
    @Entao("há mais {int} leitura de telemetria, com um atraso de {int} s")
    public void moreTelemetryReadings(int more, int seconds) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        Map<String, Object> now = telemetry(api.lastBody());
        assertThat(number(now, "readings") - number(telemetry(before), "readings")).isEqualTo(more);
        assertThat(totalDelayMs(now) - totalDelayMs(telemetry(before))).isCloseTo(seconds * 1000.0, within(1.0));
    }

    private static double totalDelayMs(Map<String, Object> telemetry) {
        Object mean = telemetry.get("meanMs");
        return mean == null ? 0 : ((Number) mean).doubleValue() * number(telemetry, "readings");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> endpoint(Map<String, Object> body, String route) {
        String[] parts = route.split(" ", 2);
        List<Map<String, Object>> endpoints = (List<Map<String, Object>>) ((Map<String, Object>) body.get("api"))
                .get("endpoints");
        return endpoints.stream()
                .filter(e -> parts[0].equals(e.get("method")) && parts[1].equals(e.get("path")))
                .findFirst()
                .orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> telemetry(Map<String, Object> body) {
        return (Map<String, Object>) body.get("telemetry");
    }

    private static long number(Map<String, Object> map, String key) {
        return ((Number) map.get(key)).longValue();
    }
}
