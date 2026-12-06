package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.cantinago.orders.domain.Geo;

public class OrderSteps {

    static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
    private static final Map<String, String> CUSTOMERS = Map.of("Inês", "ines@ua.test", "Rui", "rui@ua.test");
    static final Map<String, DayOfWeek> DAYS = Map.of(
            "terça-feira", DayOfWeek.TUESDAY, "quarta-feira", DayOfWeek.WEDNESDAY, "quinta-feira", DayOfWeek.THURSDAY);
    private static final Map<String, String> STATUS = Map.of(
            "por pagar", "AWAITING_PAYMENT", "pago", "PAID", "pronto", "READY", "atribuído", "ASSIGNED",
            "recolhido", "PICKED_UP", "entregue", "DELIVERED", "cancelado", "CANCELLED");
    private static final Map<String, String> METHODS = Map.of("MB WAY", "MBWAY", "cartão", "CARD");

    @Autowired
    private Api api;

    @Autowired
    private TestClock clock;

    @Autowired
    private JdbcTemplate jdbc;

    /** Tuesday of the scenario, in Lisbon. */
    private LocalDate tuesday;
    private long vendorId;
    private long productId;
    private Long orderId;
    private List<Map<String, Object>> queue;
    private final Map<String, Long> orderOf = new HashMap<>();

    @Dado("que são {int}:{int} de terça-feira")
    public void itIsTuesday(int hour, int minute) {
        tuesday = LocalDate.now(LISBON).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        clock.setTo(tuesday.atTime(hour, minute).atZone(LISBON).toInstant());
    }

    @E("a {string} serve das {int}:{int} às {int}:{int}")
    public void vendorServes(String vendor, int h1, int m1, int h2, int m2) {
        long id = vendorId(vendor);
        List<Map<String, Object>> windows = jdbc.queryForList(
                "SELECT opens_at, closes_at FROM vendor_hours WHERE vendor_id = ? ORDER BY opens_at", id);
        assertThat(windows.get(0).get("opens_at").toString()).startsWith("%02d:%02d".formatted(h1, m1));
        assertThat(windows.get(0).get("closes_at").toString()).startsWith("%02d:%02d".formatted(h2, m2));
        cart(vendor);
    }

    /** US2.3: as the user logged in; the answer is kept for the next steps. */
    @E("a {string} aceita encomendas das {int}:{int} às {int}:{int}")
    public void takesOrders(String vendor, int h1, int m1, int h2, int m2) {
        Map<String, Object> window = Map.of("opensAt", "%02d:%02d".formatted(h1, m1),
                "closesAt", "%02d:%02d".formatted(h2, m2));
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().put()
                        .uri("/api/vendors/{id}/order-hours", vendorId(vendor))
                        .body(Map.of("windows", List.of(window))))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @Dado("que a cliente {string} entrou na aplicação")
    public void customerLoggedIn(String name) {
        api.login(CUSTOMERS.get(name));
    }

    @Dado("que a cliente {string} tem no carrinho um prato da {string}")
    public void hasInCart(String name, String vendor) {
        cart(vendor);
    }

    /** {word}, not {double}: with "# language: pt" Cucumber would read "2.0" as twenty. */
    @Quando("indica uma morada a {word} km do campus")
    public void addressAt(String value) {
        double km = Double.parseDouble(value);
        Map<String, Object> rules = api.asCurrent(api.client().get().uri("/api/rules/orders")).retrieve().body(Api.MAP);
        double[] p = Geo.pointAtDistanceNorth(((Number) rules.get("campusLatitude")).doubleValue(),
                ((Number) rules.get("campusLongitude")).doubleValue(), km);
        place(Map.of("address", "Morada de teste", "latitude", p[0], "longitude", p[1]), lunch());
    }

    /** SCRUM-53: an address north or south of a building, to test a service area centred elsewhere. */
    @Quando("indica uma morada a {word} km a {word} do {string}")
    public void addressFrom(String value, String direction, String building) {
        double km = Double.parseDouble(value) * ("sul".equals(direction) ? -1 : 1);
        Map<String, Object> b = jdbc.queryForMap("SELECT latitude, longitude FROM buildings WHERE name = ?", building);
        double[] p = Geo.pointAtDistanceNorth(((Number) b.get("latitude")).doubleValue(),
                ((Number) b.get("longitude")).doubleValue(), km);
        place(Map.of("address", "Morada de teste", "latitude", p[0], "longitude", p[1]), lunch());
    }

    @Quando("indica a sala {string} do {string}")
    public void room(String room, String building) {
        long b = jdbc.queryForObject("SELECT id FROM buildings WHERE name = ?", Long.class, building);
        place(Map.of("buildingId", b, "room", room), lunch());
    }

    @Quando("a cliente {string} pede entrega para {word} {int}:{int}")
    public void asksDeliveryAt(String name, String day, int hour, int minute) {
        LocalDate date = tuesday.with(TemporalAdjusters.nextOrSame(DAYS.get(day)));
        place(campusRoom(), date.atTime(LocalTime.of(hour, minute)));
    }

    @Dado("que a cliente {string} tem um pedido por pagar")
    public void hasUnpaidOrder(String name) {
        cart("Cantina do Crasto");
        place(campusRoom(), lunch());
        assertThat(api.lastStatus().value()).isEqualTo(201);
    }

    @Dado("que a cliente {string} pagou um pedido da {string} para as {int}:{int}")
    public void paidOrder(String name, String vendor, int hour, int minute) {
        api.login(CUSTOMERS.get(name));
        cart(vendor);
        placeAndPay(name, hour, minute);
    }

    @Dado("que a cliente {string} pagou {string} da {string} para as {int}:{int}")
    public void paidOrderOf(String name, String product, String vendor, int hour, int minute) {
        api.login(CUSTOMERS.get(name));
        vendorId = vendorId(vendor);
        productId = jdbc.queryForObject("SELECT id FROM products WHERE vendor_id = ? AND name = ?", Long.class,
                vendorId, product);
        placeAndPay(name, hour, minute);
    }

    private void placeAndPay(String name, int hour, int minute) {
        place(campusRoom(), tuesday.atTime(hour, minute));
        assertThat(api.lastStatus().value()).isEqualTo(201);
        pays("MB WAY");
        assertThat(api.lastStatus().value()).isEqualTo(200);
        orderOf.put(name, orderId);
    }

    @Quando("consulta a fila da {string}")
    public void readsQueue(String vendor) {
        ResponseEntity<List<Map<String, Object>>> res = api.asCurrent(api.client().get()
                        .uri("/api/vendors/{id}/orders", vendorId(vendor)))
                .retrieve().toEntity(new org.springframework.core.ParameterizedTypeReference<>() {});
        queue = res.getBody();
    }

    @Entao("a fila tem os pedidos de {string} e {string}, por esta ordem")
    public void queueOrder(String first, String second) {
        assertThat(queue).extracting(o -> ((Number) o.get("id")).longValue())
                .containsExactly(orderOf.get(first), orderOf.get(second));
    }

    @Entao("o pedido de {string} está assinalado com {string} esgotado")
    public void flagged(String name, String product) {
        assertThat(queued(name).get("soldOut")).isEqualTo(List.of(product));
    }

    @Entao("o pedido de {string} não está assinalado")
    public void notFlagged(String name) {
        assertThat(queued(name).get("soldOut")).isEqualTo(List.of());
    }

    private Map<String, Object> queued(String name) {
        return queue.stream().filter(o -> orderOf.get(name).equals(((Number) o.get("id")).longValue()))
                .findFirst().orElseThrow();
    }

    @Entao("a fila está vazia")
    public void queueEmpty() {
        assertThat(queue).isEmpty();
    }

    @Quando("marca o pedido de {string} como pronto")
    public void marksReady(String name) {
        ResponseEntity<String> res = api.asCurrent(api.client().post()
                .uri("/api/orders/{id}/ready", orderOf.get(name))).retrieve().toEntity(String.class);
        api.remember(res.getStatusCode(), null);
    }

    @Quando("{string} entra na aplicação e marca o pedido de {string} como pronto")
    public void logsInAndMarksReady(String email, String name) {
        api.login(email);
        marksReady(name);
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @E("o pedido de {string} está pronto")
    public void isReady(String name) {
        jdbc.update("UPDATE orders SET status = 'READY', ready_at = now() WHERE id = ?", orderOf.get(name));
    }

    @Entao("o pedido de {string} fica {string}")
    public void orderOfIs(String name, String status) {
        assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, orderOf.get(name)))
                .isEqualTo(STATUS.get(status));
    }

    @Quando("a cliente {string} cancela o pedido")
    public void cancels(String name) {
        api.login(CUSTOMERS.get(name));
        ResponseEntity<String> res = api.asCurrent(api.client().post()
                .uri("/api/orders/{id}/cancel", orderOf.get(name))).retrieve().toEntity(String.class);
        api.remember(res.getStatusCode(), null);
    }

    @E("o pagamento do pedido de {string} é reembolsado")
    public void refunded(String name) {
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM charges WHERE order_id = ? AND type = 'REFUND' AND status = 'ACCEPTED'",
                Integer.class, orderOf.get(name))).isEqualTo(1);
    }

    @Quando("paga com {string}")
    public void pays(String method) {
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post()
                        .uri("/api/orders/{id}/payment", orderId).body(Map.of("method", METHODS.get(method))))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @Entao("o pedido é aceite")
    public void accepted() {
        assertThat(api.lastStatus().value()).isEqualTo(201);
    }

    @Entao("o pedido é recusado")
    public void refused() {
        assertThat(api.lastStatus().value()).isEqualTo(422);
    }

    @Entao("a taxa de entrega do pedido é {word} €")
    public void feeIs(String fee) {
        assertThat(api.lastStatus().value()).isEqualTo(201);
        assertThat(new BigDecimal(api.lastBody().get("deliveryFee").toString())).isEqualByComparingTo(fee);
    }

    @Entao("o pedido fica {string}")
    public void orderIs(String status) {
        Map<String, Object> order = api.asCurrent(api.client().get().uri("/api/orders/{id}", orderId))
                .retrieve().body(Api.MAP);
        assertThat(order.get("status")).isEqualTo(STATUS.get(status));
    }

    Long orderId() {
        return orderId;
    }

    private void cart(String vendor) {
        vendorId = vendorId(vendor);
        productId = jdbc.queryForObject(
                "SELECT id FROM products p WHERE vendor_id = ? AND NOT sold_out AND NOT EXISTS"
                        + " (SELECT 1 FROM product_days d WHERE d.product_id = p.id) ORDER BY id LIMIT 1",
                Long.class, vendorId);
    }

    private Map<String, Object> campusRoom() {
        long b = jdbc.queryForObject("SELECT id FROM buildings WHERE name = 'Edifício 4 — DETI'", Long.class);
        return Map.of("buildingId", b, "room", "4.2.15");
    }

    /** 12:30 on the scenario's Tuesday: inside the lunch window and far enough ahead. */
    private LocalDateTime lunch() {
        return tuesday.atTime(12, 30);
    }

    private void place(Map<String, Object> location, LocalDateTime at) {
        Map<String, Object> body = new HashMap<>();
        body.put("vendorId", vendorId);
        body.put("lines", List.of(Map.of("productId", productId, "quantity", 1)));
        body.put("location", location);
        body.put("deliverAt", at.atZone(LISBON).toInstant().toString());
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post().uri("/api/orders").body(body))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
        if (res.getStatusCode().value() == 201) {
            orderId = ((Number) res.getBody().get("id")).longValue();
        }
    }

    private long vendorId(String name) {
        return jdbc.queryForObject("SELECT id FROM vendors WHERE name = ?", Long.class, name);
    }
}
