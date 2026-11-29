package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.After;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;
import pt.ua.cantinago.fleet.domain.Station;
import pt.ua.cantinago.fleet.domain.StationRepository;

public class RulesSteps {

    @Autowired
    private Api api;

    @Autowired
    private UsageRulesService rules;

    @Autowired
    private StationRepository stations;

    private UsageRules originalRules;
    private final Map<Long, Integer> originalCapacity = new HashMap<>();

    @Dado("que a duração máxima de uso é {int} minutos")
    public void maxDurationIs(int minutes) {
        UsageRules current = rules.current();
        if (originalRules == null) {
            originalRules = current;
        }
        rules.update(new UsageRules(minutes, current.minBattery(), current.reservationMinutes(), current.deposit(),
                current.overtimeBlockMinutes(), current.overtimeBlockPrice(), current.safetyTrainingRequired(),
                current.slaNormalHours(), current.slaCriticalHours()));
    }

    @Quando("define a duração máxima para {int} minutos")
    public void setsMaxDuration(int minutes) {
        put(minutes, rules.current().minBattery());
    }

    @Quando("define a bateria mínima para {int} %")
    public void setsMinBattery(int minBattery) {
        put(rules.current().maxRentalMinutes(), minBattery);
    }

    private void put(int maxRentalMinutes, int minBattery) {
        UsageRules current = rules.current();
        if (originalRules == null) {
            originalRules = current;
        }
        Map<String, Object> body = new HashMap<>(Map.of(
                "maxRentalMinutes", maxRentalMinutes,
                "minBattery", minBattery,
                "reservationMinutes", current.reservationMinutes(),
                "deposit", current.deposit(),
                "overtimeBlockMinutes", current.overtimeBlockMinutes(),
                "overtimeBlockPrice", current.overtimeBlockPrice(),
                "safetyTrainingRequired", current.safetyTrainingRequired(),
                "slaNormalHours", current.slaNormalHours(),
                "slaCriticalHours", current.slaCriticalHours()));
        ResponseEntity<String> res = api.asCurrent(api.client().put().uri("/api/rules").body(body))
                .retrieve().toEntity(String.class);
        api.remember(res.getStatusCode(), null);
    }

    @Quando("define a capacidade da estação {string} para {int}")
    public void setsCapacity(String name, int capacity) {
        Station station = station(name);
        originalCapacity.putIfAbsent(station.getId(), station.getCapacity());
        ResponseEntity<String> res = api.asCurrent(api.client().put()
                        .uri("/api/stations/{id}/capacity", station.getId())
                        .body(Map.of("capacity", capacity)))
                .retrieve().toEntity(String.class);
        api.remember(res.getStatusCode(), null);
    }

    @Entao("a estação {string} tem capacidade para {int} e-bikes")
    public void hasCapacity(String name, int capacity) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        assertThat(station(name).getCapacity()).isEqualTo(capacity);
    }

    @After
    public void restore() {
        if (originalRules != null) {
            rules.update(originalRules);
        }
        originalCapacity.forEach((id, capacity) -> {
            Station s = stations.findById(id).orElseThrow();
            s.setCapacity(capacity);
            stations.save(s);
        });
    }

    private Station station(String name) {
        return stations.findAll().stream().filter(s -> s.getName().equals(name)).findFirst().orElseThrow();
    }
}
