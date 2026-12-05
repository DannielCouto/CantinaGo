package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;

/** US5.3: couriers expected per hour, as the manager sees them. */
public class CoverageSteps {

    private static final Map<String, String> PEOPLE = Map.of("Marta", "marta@ua.test");
    private static final Map<String, String> DAYS = Map.of("segunda-feira", "MONDAY", "terça-feira", "TUESDAY",
            "quarta-feira", "WEDNESDAY", "quinta-feira", "THURSDAY", "sexta-feira", "FRIDAY", "sábado", "SATURDAY",
            "domingo", "SUNDAY");

    @Autowired
    private Api api;

    private Map<String, Object> grid;

    @Quando("a gestora {string} consulta os estafetas previstos por hora")
    public void looks(String manager) {
        api.login(PEOPLE.get(manager));
        grid = api.asCurrent(api.client().get().uri("/api/kpis/couriers-per-hour")).retrieve().body(Api.MAP);
        assertThat(grid).isNotNull();
    }

    @Entao("na {word} às {int}h estão previstos {int} estafetas")
    public void expected(String day, int hour, int count) {
        assertThat(count(day, hour)).isEqualTo(count);
    }

    @Entao("na {word} às {int}h faltam estafetas")
    public void isShort(String day, int hour) {
        assertThat(count(day, hour)).isLessThan(minimum());
    }

    @Entao("na {word} às {int}h não faltam estafetas")
    public void isNotShort(String day, int hour) {
        assertThat(count(day, hour)).isGreaterThanOrEqualTo(minimum());
    }

    private int minimum() {
        return ((Number) grid.get("minimum")).intValue();
    }

    @SuppressWarnings("unchecked")
    private int count(String day, int hour) {
        List<Integer> hours = (List<Integer>) grid.get("hours");
        Map<String, Object> d = ((List<Map<String, Object>>) grid.get("days")).stream()
                .filter(x -> x.get("day").equals(DAYS.get(day))).findFirst().orElseThrow();
        return ((List<Number>) d.get("counts")).get(hours.indexOf(hour)).intValue();
    }
}
