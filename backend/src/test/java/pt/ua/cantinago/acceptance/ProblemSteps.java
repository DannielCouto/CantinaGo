package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** SCRUM-61: a delivered order of Inês, a report with a photo, and the assistance's decision. */
public class ProblemSteps {

    private static final Map<String, String> PEOPLE = Map.of("Inês", "ines@ua.test", "Sofia", "sofia@ua.test");
    private static final Map<String, String> STATUS = Map.of("aprovado", "APPROVED", "recusado", "REJECTED");
    /** The smallest valid PNG header is enough: the photo is stored and served as it came. */
    private static final byte[] PHOTO = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};

    @Autowired
    private Api api;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestClock clock;

    private long order;
    private long problem;

    @Dado("que a cliente {string} recebeu um pedido com {string} e {string}")
    public void received(String customer, String first, String second) {
        api.login(PEOPLE.get(customer));
        long vendor = jdbc.queryForObject("SELECT id FROM vendors WHERE name = 'Cantina do Crasto'", Long.class);
        long building = jdbc.queryForObject("SELECT id FROM buildings WHERE name = 'Edifício 4 — DETI'", Long.class);
        Map<String, Object> placed = api.asCurrent(api.client().post().uri("/api/orders").body(Map.of(
                        "vendorId", vendor,
                        "lines", List.of(Map.of("productId", product(vendor, first), "quantity", 1),
                                Map.of("productId", product(vendor, second), "quantity", 1)),
                        "location", Map.of("buildingId", building, "room", "4.2.15"),
                        "deliverAt", clock.instant().plus(Duration.ofMinutes(90)).toString())))
                .retrieve().body(Api.MAP);
        order = ((Number) placed.get("id")).longValue();
        ResponseEntity<String> paid = api.asCurrent(api.client().post().uri("/api/orders/{id}/payment", order)
                .body(Map.of("method", "MBWAY"))).retrieve().toEntity(String.class);
        assertThat(paid.getStatusCode().value()).isEqualTo(200);
        jdbc.update("UPDATE orders SET status = 'DELIVERED', delivered_at = ? WHERE id = ?",
                Timestamp.from(clock.instant()), order);
    }

    @E("a cliente {string} reporta que faltou a {string}, com fotografia")
    public void reports(String customer, String dish) {
        api.login(PEOPLE.get(customer));
        long vendor = jdbc.queryForObject("SELECT vendor_id FROM orders WHERE id = ?", Long.class, order);
        HttpHeaders jsonPart = new HttpHeaders();
        jsonPart.setContentType(MediaType.APPLICATION_JSON);
        HttpHeaders photoPart = new HttpHeaders();
        photoPart.setContentType(MediaType.IMAGE_PNG);
        photoPart.setContentDisposition(ContentDisposition.formData().name("photo").filename("saco.png").build());
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("report", new HttpEntity<>(Map.of("description", "Faltou a " + dish,
                "items", List.of(Map.of("productId", product(vendor, dish), "quantity", 1))), jsonPart));
        body.add("photo", new HttpEntity<>(PHOTO, photoPart));
        Map<String, Object> created = api.asCurrent(api.client().post().uri("/api/orders/{id}/problem", order)
                        .contentType(MediaType.MULTIPART_FORM_DATA).body(body))
                .retrieve().body(Api.MAP);
        problem = ((Number) created.get("id")).longValue();
    }

    @Quando("a operadora {string} aprova o reembolso")
    public void approves(String operator) {
        api.login(PEOPLE.get(operator));
        ResponseEntity<String> res = api.asCurrent(api.client().post().uri("/api/assistance/problems/{id}/approve", problem))
                .retrieve().toEntity(String.class);
        assertThat(res.getStatusCode().value()).isEqualTo(200);
    }

    @Quando("a operadora {string} recusa o reembolso porque {string}")
    public void rejects(String operator, String reason) {
        api.login(PEOPLE.get(operator));
        ResponseEntity<String> res = api.asCurrent(api.client().post().uri("/api/assistance/problems/{id}/reject", problem)
                .body(Map.of("reason", reason))).retrieve().toEntity(String.class);
        assertThat(res.getStatusCode().value()).isEqualTo(200);
    }

    @Entao("a cliente {string} vê o problema {string}")
    public void customerSees(String customer, String status) {
        assertThat(problemOf(customer)).containsEntry("status", STATUS.get(status));
    }

    @Entao("a cliente {string} vê o problema {string}, com o motivo {string}")
    public void customerSeesWithReason(String customer, String status, String reason) {
        assertThat(problemOf(customer)).containsEntry("status", STATUS.get(status))
                .containsEntry("rejectionReason", reason);
    }

    @E("é reembolsado {word} € do pedido")
    public void refunded(String amount) {
        assertThat(jdbc.queryForObject("SELECT amount FROM charges WHERE order_id = ? AND type = 'PARTIAL_REFUND'"
                + " AND status = 'ACCEPTED'", BigDecimal.class, order)).isEqualByComparingTo(amount);
    }

    @E("nada é reembolsado do pedido")
    public void nothingRefunded() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM charges WHERE order_id = ? AND type <> 'ORDER'",
                Integer.class, order)).isZero();
    }

    @Entao("a operadora {string} vê a fotografia do problema")
    public void operatorSeesPhoto(String operator) {
        api.login(PEOPLE.get(operator));
        List<Map<String, Object>> pending = api.asCurrent(api.client().get().uri("/api/assistance/problems"))
                .retrieve().body(new ParameterizedTypeReference<>() {});
        assertThat(pending).anyMatch(p -> ((Number) p.get("id")).longValue() == problem
                && Boolean.TRUE.equals(p.get("hasPhoto")));
        ResponseEntity<byte[]> photo = api.asCurrent(api.client().get().uri("/api/problems/{id}/photo", problem))
                .retrieve().toEntity(byte[].class);
        assertThat(photo.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_PNG);
        assertThat(photo.getBody()).isEqualTo(PHOTO);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> problemOf(String customer) {
        api.login(PEOPLE.get(customer));
        Map<String, Object> o = api.asCurrent(api.client().get().uri("/api/orders/{id}", order)).retrieve().body(Api.MAP);
        return (Map<String, Object>) o.get("problem");
    }

    private long product(long vendor, String name) {
        return jdbc.queryForObject("SELECT id FROM products WHERE vendor_id = ? AND name = ?", Long.class, vendor, name);
    }
}
