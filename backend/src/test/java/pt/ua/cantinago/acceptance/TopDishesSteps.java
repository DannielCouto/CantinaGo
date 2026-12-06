package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.jdbc.core.JdbcTemplate;

/** SCRUM-64 (US11.2): orders of a point of sale in the past, and the staff's top dishes. */
public class TopDishesSteps {

    private static final Map<String, String> STATUS = Map.of("entregue", "DELIVERED", "cancelado", "CANCELLED");
    private static final Pattern AGO = Pattern.compile("(\\d+) dias?(?: e (\\d+) min)?");

    @Autowired
    private Api api;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestClock clock;

    private int status;
    private List<Map<String, Object>> dishes;

    @Dado("que a {string} teve estes pedidos:")
    public void hadOrders(String vendor, DataTable table) {
        long vendorId = jdbc.queryForObject("SELECT id FROM vendors WHERE name = ?", Long.class, vendor);
        long ines = jdbc.queryForObject("SELECT id FROM users WHERE email = 'ines@ua.test'", Long.class);
        for (Map<String, String> row : table.asMaps()) {
            Map<String, Object> product = jdbc.queryForMap(
                    "SELECT id, name, price FROM products WHERE vendor_id = ? AND name = ?", vendorId, row.get("prato"));
            Timestamp at = Timestamp.from(ago(row.get("entrega há")));
            int quantity = Integer.parseInt(row.get("quantidade"));
            long id = jdbc.queryForObject("""
                    INSERT INTO orders (customer_id, vendor_id, vendor_name, status, location_kind, address, latitude,
                        longitude, deliver_at, created_at, items_total, delivery_fee, tip, delivery_code, pickup_token)
                    VALUES (?, ?, ?, ?, 'ADDRESS', 'Rua de Teste, 1', 40.63, -8.65, ?, ?, ?, 1.50, 0, '4821', ?)
                    RETURNING id""", Long.class,
                    ines, vendorId, vendor, STATUS.get(row.get("estado")), at, at,
                    ((BigDecimal) product.get("price")).multiply(BigDecimal.valueOf(quantity)),
                    "t-" + java.util.UUID.randomUUID().toString().replace("-", ""));
            jdbc.update("INSERT INTO order_lines (order_id, position, product_id, product_name, unit_price, quantity)"
                    + " VALUES (?, 0, ?, ?, ?, ?)", id, product.get("id"), product.get("name"), product.get("price"),
                    quantity);
        }
    }

    private Instant ago(String text) {
        Matcher m = AGO.matcher(text);
        assertThat(m.matches()).as("'%s' reads like '7 dias' or '7 dias e 1 min'", text).isTrue();
        Duration d = Duration.ofDays(Long.parseLong(m.group(1)));
        if (m.group(2) != null) {
            d = d.plusMinutes(Long.parseLong(m.group(2)));
        }
        return clock.instant().minus(d);
    }

    @Quando("{string} consulta os pratos mais pedidos dos últimos {int} dias")
    public void looksUp(String email, int days) {
        api.login(email);
        long crasto = jdbc.queryForObject("SELECT id FROM vendors WHERE name = 'Cantina do Crasto'", Long.class);
        String uri = "/api/vendors/{id}/top-dishes?days={d}";
        status = api.asCurrent(api.client().get().uri(uri, crasto, days)).retrieve().toEntity(String.class)
                .getStatusCode().value();
        dishes = status == 200
                ? api.asCurrent(api.client().get().uri(uri, crasto, days)).retrieve()
                        .body(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                : null;
    }

    @Entao("vê os pratos:")
    public void sees(DataTable table) {
        assertThat(status).isEqualTo(200);
        List<List<Object>> got = dishes.stream()
                .map(d -> List.<Object>of(d.get("name"), d.get("quantity"), d.get("orders")))
                .toList();
        List<List<Object>> expected = table.asMaps().stream()
                .map(r -> List.<Object>of(r.get("prato"), Integer.parseInt(r.get("quantidade")),
                        Integer.parseInt(r.get("pedidos"))))
                .toList();
        assertThat(got).isEqualTo(expected);
    }

    @Entao("a consulta dos pratos é recusada com o estado {int}")
    public void refused(int status) {
        assertThat(this.status).isEqualTo(status);
    }
}
