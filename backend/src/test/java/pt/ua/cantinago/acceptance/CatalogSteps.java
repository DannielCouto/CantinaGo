package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

public class CatalogSteps {

    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {};

    @Autowired
    private Api api;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestClock clock;

    private List<Map<String, Object>> menu;

    @Quando("a cliente consulta a ementa da {string}")
    public void customerReadsMenu(String vendor) {
        menu = api.client().get().uri("/api/vendors/{id}/products", vendorId(vendor)).retrieve().body(LIST);
    }

    @Quando("a cliente consulta a ementa da {string} de {word}")
    public void customerReadsMenuOf(String vendor, String day) {
        LocalDate today = LocalDate.ofInstant(clock.instant(), OrderSteps.LISBON);
        LocalDate date = today.with(TemporalAdjusters.nextOrSame(OrderSteps.DAYS.get(day)));
        menu = api.client().get().uri("/api/vendors/{id}/products?date={date}", vendorId(vendor), date)
                .retrieve().body(LIST);
    }

    @Entao("a ementa tem {string} e não tem {string}")
    public void menuHasAndHasNot(String present, String absent) {
        assertThat(menu).extracting(p -> p.get("name")).contains(present).doesNotContain(absent);
    }

    @Dado("que o produto {string} da {string} está esgotado")
    public void productIsSoldOut(String product, String vendor) {
        jdbc.update("UPDATE products SET sold_out = TRUE WHERE name = ? AND vendor_id = ?", product, vendorId(vendor));
    }

    @Quando("marca o produto {string} da {string} como esgotado")
    public void marksSoldOut(String product, String vendor) {
        long v = vendorId(vendor);
        long p = jdbc.queryForObject("SELECT id FROM products WHERE name = ? AND vendor_id = ?", Long.class, product, v);
        ResponseEntity<String> res = api.asCurrent(api.client().put()
                        .uri("/api/vendors/{v}/products/{p}/sold-out", v, p).body(Map.of("soldOut", true)))
                .retrieve().toEntity(String.class);
        api.remember(res.getStatusCode(), null);
    }

    @Entao("a ementa tem {int} produtos")
    public void menuHas(int count) {
        assertThat(menu).hasSize(count);
    }

    /** {word}, not {bigdecimal}: with "# language: pt" Cucumber would read "4.50" as 450. */
    @E("o produto {string} custa {word} € e está disponível")
    public void productCosts(String name, String price) {
        Map<String, Object> p = product(name);
        assertThat(new BigDecimal(p.get("price").toString())).isEqualByComparingTo(price);
        assertThat(p.get("available")).isEqualTo(true);
    }

    @Entao("o produto {string} aparece como indisponível")
    public void productUnavailable(String name) {
        assertThat(product(name).get("available")).isEqualTo(false);
    }

    @Entao("o produto {string} da {string} fica indisponível para encomenda")
    public void unavailableForOrders(String name, String vendor) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        customerReadsMenu(vendor);
        productUnavailable(name);
    }

    private Map<String, Object> product(String name) {
        return menu.stream().filter(p -> name.equals(p.get("name"))).findFirst().orElseThrow();
    }

    private long vendorId(String name) {
        return jdbc.queryForObject("SELECT id FROM vendors WHERE name = ?", Long.class, name);
    }
}
