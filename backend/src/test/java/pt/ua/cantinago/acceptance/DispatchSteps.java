package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.cantinago.orders.domain.Geo;

/** US6.1, US4.3, US3.7, US9.1: named orders (P-101...) are created in the state each scenario needs. */
public class DispatchSteps {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");

    private static final Map<String, String> PEOPLE = Map.of(
            "Tiago", "tiago@ua.test", "Estafeta 2", "estafeta2@ua.test", "Inês", "ines@ua.test", "Rui", "rui@ua.test",
            "Sofia", "sofia@ua.test", "Marta", "marta@ua.test");
    private static final Map<String, String> BIKE_OF_TYPE = Map.of("normal", "EB-07", "carga", "EB-11");
    private static final Map<String, String> STATUS = Map.of(
            "pronto", "READY", "atribuído", "ASSIGNED", "recolhido", "PICKED_UP", "entregue", "DELIVERED",
            "cancelado", "CANCELLED");

    @Autowired
    private Api api;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestClock clock;

    private final Map<String, Long> orders = new HashMap<>();
    private Long current;
    private BigDecimal earningsBefore;
    private List<Map<String, Object>> deliveries;
    private Map<String, Object> delivery;
    private final Map<String, String> oldPickupTokens = new HashMap<>();

    @Dado("que o pedido {string} está pronto")
    public void orderReady(String name) {
        orders.put(name, insert("READY", null, "4821", 1.50));
    }

    /** BR19: couriers are also customers. */
    @Dado("que o pedido {string} do cliente {string} está pronto")
    public void orderOfReady(String name, String customer) {
        orders.put(name, insert(customer, "READY", null, "4821", 1.50));
    }

    @Dado("que o estafeta {string} tem em uso uma e-bike do tipo {string}")
    public void hasBikeOfType(String courier, String type) {
        unlock(courier, BIKE_OF_TYPE.get(type));
    }

    /** SCRUM-49: as if telemetry had just reported the bike there. */
    @Dado("que a e-bike do estafeta {string} está junto a {string} com {int} % de bateria")
    public void bikeAt(String courier, String vendor, int battery) {
        Map<String, Object> at = jdbc.queryForMap("SELECT latitude, longitude FROM vendors WHERE name = ?", vendor);
        int updated = jdbc.update("UPDATE ebikes SET battery = ?, latitude = ?, longitude = ?, last_telemetry_at = ?"
                        + " WHERE id = (SELECT ebike_id FROM rentals WHERE courier_id = ? AND ended_at IS NULL)",
                battery, at.get("latitude"), at.get("longitude"), Timestamp.from(clock.instant()), userId(courier));
        assertThat(updated).isEqualTo(1);
    }

    @Dado("que o pedido {string} de {string} está pronto para entregar a {int} km dali")
    public void readyKmAway(String name, String vendor, int km) {
        Map<String, Object> at = jdbc.queryForMap("SELECT latitude, longitude FROM vendors WHERE name = ?", vendor);
        double[] to = pt.ua.cantinago.orders.domain.Geo.pointAtDistanceNorth(
                ((Number) at.get("latitude")).doubleValue(), ((Number) at.get("longitude")).doubleValue(), km);
        orders.put(name, insertAt(vendor, to[0], to[1], clock.instant()));
    }

    @Dado("que o pedido {string} de {string} está pronto para as {word}")
    public void readyFor(String name, String vendor, String time) {
        java.time.ZoneId lisbon = java.time.ZoneId.of("Europe/Lisbon");
        Instant deliverAt = java.time.LocalDate.now(clock.withZone(lisbon))
                .atTime(java.time.LocalTime.parse(time)).atZone(lisbon).toInstant();
        Map<String, Object> deti = jdbc.queryForMap(
                "SELECT latitude, longitude FROM buildings WHERE name = 'Edifício 4 — DETI'");
        orders.put(name, insertAt(vendor, ((Number) deti.get("latitude")).doubleValue(),
                ((Number) deti.get("longitude")).doubleValue(), deliverAt));
    }

    @E("tem {int} pedidos aceites por entregar")
    public void carrying(int count) {
        long tiago = userId("Tiago");
        for (int i = 0; i < count; i++) {
            insert("ASSIGNED", tiago, "4821", 1.50);
        }
    }

    @Quando("o estafeta {string} tenta aceitar o pedido {string}")
    public void triesToAccept(String courier, String name) {
        api.login(PEOPLE.get(courier));
        api.asCurrent(api.client().post().uri("/api/deliveries/offer")).retrieve().toEntity(String.class);
        post("/api/deliveries/{id}/accept", orders.get(name), null);
    }

    @Entao("o estafeta {string} é avisado de {int} pedido(s) pronto(s)")
    public void toldOfReadyOrders(String courier, int count) {
        api.login(PEOPLE.get(courier));
        Map<String, Object> waiting = api.asCurrent(api.client().get().uri("/api/deliveries/waiting"))
                .retrieve().body(Api.MAP);
        assertThat(waiting).containsEntry("count", count);
    }

    @Entao("o pedido {string} é-lhe atribuído")
    public void assigned(String name) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        assertThat(status(name)).isEqualTo("ASSIGNED");
    }

    @Entao("o pedido {string} não lhe é atribuído")
    public void notAssigned(String name) {
        assertThat(api.lastStatus().value()).isEqualTo(409);
        assertThat(status(name)).isEqualTo("READY");
    }

    @Dado("que o pedido {string} foi proposto ao estafeta {string}")
    public void proposed(String name, String courier) {
        orderReady(name);
        unlock(courier, "EB-07");
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post().uri("/api/deliveries/offer"))
                .retrieve().toEntity(Api.MAP);
        assertThat(((Number) res.getBody().get("orderId")).longValue()).isEqualTo(orders.get(name));
    }

    @Quando("o estafeta {string} desliga o estado {string}")
    public void switchesOff(String courier, String state) {
        switchAvailability(courier, false);
    }

    @Dado("que o estafeta {string} desligou o estado {string}")
    public void switchedOff(String courier, String state) {
        switchAvailability(courier, false);
    }

    @Quando("o estafeta {string} liga o estado {string}")
    public void switchesOn(String courier, String state) {
        switchAvailability(courier, true);
    }

    @Entao("não é proposto nenhum pedido ao estafeta {string}")
    public void noOffer(String courier) {
        api.login(PEOPLE.get(courier));
        ResponseEntity<String> res = api.asCurrent(api.client().post().uri("/api/deliveries/offer"))
                .retrieve().toEntity(String.class);
        assertThat(res.getStatusCode().value()).isEqualTo(204);
        Map<String, Object> waiting = api.asCurrent(api.client().get().uri("/api/deliveries/waiting"))
                .retrieve().body(Api.MAP);
        assertThat(waiting).containsEntry("count", 0);
    }

    @Entao("o pedido {string} é proposto ao estafeta {string}")
    public void isOffered(String name, String courier) {
        api.login(PEOPLE.get(courier));
        Map<String, Object> offer = api.asCurrent(api.client().post().uri("/api/deliveries/offer"))
                .retrieve().body(Api.MAP);
        assertThat(offer).isNotNull();
        assertThat(((Number) offer.get("orderId")).longValue()).isEqualTo(orders.get(name));
    }

    @Quando("passam {int} segundos sem resposta")
    public void secondsPass(int seconds) {
        clock.advance(Duration.ofSeconds(seconds));
    }

    @Entao("o pedido {string} deixa de estar proposto ao estafeta {string}")
    public void noLongerProposed(String name, String courier) {
        api.login(PEOPLE.get(courier));
        post("/api/deliveries/{id}/accept", orders.get(name), null);
        assertThat(api.lastStatus().value()).isEqualTo(409);
    }

    @E("volta a estar disponível para outros estafetas")
    public void availableToOthers() {
        unlock("Estafeta 2", "EB-08");
        Map<String, Object> offer = api.asCurrent(api.client().post().uri("/api/deliveries/offer"))
                .retrieve().body(Api.MAP);
        assertThat(((Number) offer.get("orderId")).longValue()).isEqualTo(orders.values().iterator().next());
    }

    @Dado("que o pedido {string} foi aceite pelo estafeta {string}")
    public void acceptedBy(String name, String courier) {
        orders.put(name, insert("ASSIGNED", userId(courier), "4821", 1.50));
    }

    @Quando("lê o QR do pedido {string} para entregar o pedido {string}")
    public void readsQr(String qrOf, String name) {
        String token = jdbc.queryForObject("SELECT pickup_token FROM orders WHERE id = ?", String.class, orders.get(qrOf));
        post("/api/orders/{id}/pickup", orders.get(name), Map.of("token", token));
    }

    @Entao("o pedido {string} fica {string}")
    public void orderIs(String name, String expected) {
        assertThat(status(name)).isEqualTo(STATUS.get(expected));
    }

    @Dado("que o estafeta {string} recolheu o pedido {string} do cliente {string}")
    public void pickedUp(String courier, String name, String customer) {
        orders.put(name, insert("PICKED_UP", userId(courier), "0000", 1.50));
        jdbc.update("UPDATE orders SET customer_id = ?, picked_up_at = ? WHERE id = ?", userId(customer),
                Timestamp.from(clock.instant()), orders.get(name));
        current = orders.get(name);
    }

    @Quando("o estafeta {string} consulta as suas entregas")
    public void listsDeliveries(String courier) {
        api.login(PEOPLE.get(courier));
        deliveries = api.asCurrent(api.client().get().uri("/api/deliveries")).retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    @Entao("a entrega do pedido {string} mostra o cliente {string}")
    public void deliveryShowsCustomer(String name, String customer) {
        delivery = deliveries.stream()
                .filter(d -> ((Number) d.get("id")).longValue() == orders.get(name))
                .findFirst().orElseThrow();
        assertThat(delivery).containsEntry("customerName", customer);
    }

    @E("não mostra o email nem o código de entrega do cliente")
    public void deliveryHidesEmailAndCode() {
        assertThat(delivery).doesNotContainKey("deliveryCode");
        assertThat(delivery.toString()).doesNotContain("@ua.test");
    }

    @E("o código de entrega do pedido {string} é {string}")
    public void codeIs(String name, String code) {
        jdbc.update("UPDATE orders SET delivery_code = ? WHERE id = ?", code, orders.get(name));
    }

    @Quando("o estafeta {string} introduz o código {string}")
    public void entersCode(String courier, String code) {
        api.login(PEOPLE.get(courier));
        post("/api/deliveries/{id}/deliver", current, Map.of("code", code));
    }

    @Dado("que a cliente {string} fez um pedido com entrega em {string}")
    public void customerOrdered(String customer, String where) {
        api.login(PEOPLE.get(customer));
        Map<String, Object> location = where.startsWith("edifício")
                ? Map.of("buildingId", jdbc.queryForObject(
                        "SELECT id FROM buildings WHERE name = 'Edifício 4 — DETI'", Long.class), "room", "4.2.15")
                : addressAt(1.5);
        long vendor = jdbc.queryForObject("SELECT id FROM vendors WHERE name = 'Cantina do Crasto'", Long.class);
        long product = jdbc.queryForObject("SELECT id FROM products p WHERE vendor_id = ? AND NOT EXISTS"
                + " (SELECT 1 FROM product_days d WHERE d.product_id = p.id) ORDER BY id LIMIT 1", Long.class, vendor);
        Instant at = clock.instant().plus(Duration.ofMinutes(90));
        Map<String, Object> order = api.asCurrent(api.client().post().uri("/api/orders").body(Map.of(
                        "vendorId", vendor, "lines", List.of(Map.of("productId", product, "quantity", 1)),
                        "location", location, "deliverAt", at.toString())))
                .retrieve().body(Api.MAP);
        current = ((Number) order.get("id")).longValue();
        post("/api/orders/{id}/payment", current, Map.of("method", "MBWAY"));
        assertThat(api.lastStatus().value()).isEqualTo(200);
        jdbc.update("UPDATE orders SET status = 'READY', ready_at = ? WHERE id = ?", Timestamp.from(clock.instant()), current);
    }

    @E("o estafeta {string} aceitou o pedido")
    public void courierAccepted(String courier) {
        earningsBefore = earnings(courier);
        unlock(courier, "EB-07");
        Map<String, Object> offer = api.asCurrent(api.client().post().uri("/api/deliveries/offer"))
                .retrieve().body(Api.MAP);
        assertThat(((Number) offer.get("orderId")).longValue()).isEqualTo(current);
        post("/api/deliveries/{id}/accept", current, null);
        assertThat(api.lastStatus().value()).isEqualTo(200);
        jdbc.update("UPDATE orders SET status = 'PICKED_UP', picked_up_at = ? WHERE id = ?",
                Timestamp.from(clock.instant()), current);
    }

    @Quando("o estafeta {string} confirma a entrega")
    public void confirms(String courier) {
        String code = jdbc.queryForObject("SELECT delivery_code FROM orders WHERE id = ?", String.class, current);
        entersCode(courier, code);
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @Entao("a taxa de entrega cobrada foi {word} €")
    public void feeCharged(String fee) {
        assertThat(jdbc.queryForObject("SELECT delivery_fee FROM orders WHERE id = ?", BigDecimal.class, current))
                .isEqualByComparingTo(fee);
    }

    @E("os ganhos do estafeta {string} aumentam {word} €")
    public void earningsGrow(String courier, String amount) {
        assertThat(earnings(courier).subtract(earningsBefore)).isEqualByComparingTo(amount);
    }

    @Quando("o pedido {string} é cancelado")
    public void cancelled(String name) {
        earningsBefore = earnings("Tiago");
        // No role cancels an accepted order yet (US6.4 is a Could); the state is set directly.
        jdbc.update("UPDATE orders SET status = 'CANCELLED' WHERE id = ?", orders.get(name));
    }

    @Entao("os ganhos do estafeta {string} não mudam")
    public void earningsUnchanged(String courier) {
        assertThat(earnings(courier)).isEqualByComparingTo(earningsBefore);
    }

    @Quando("o estafeta {string} reporta que o cliente está ausente")
    public void reportsAbsentCustomer(String courier) {
        api.login(PEOPLE.get(courier));
        post("/api/deliveries/{id}/incident", current,
                Map.of("kind", "CUSTOMER_ABSENT", "description", "Ninguém abre a porta"));
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @Entao("a operadora {string} vê o incidente {string} no topo, com o email {string}")
    public void operatorSeesIncident(String operator, String description, String email) {
        api.login(PEOPLE.get(operator));
        List<Map<String, Object>> list = api.asCurrent(api.client().get().uri("/api/assistance/orders")).retrieve()
                .body(new ParameterizedTypeReference<>() {});
        Map<String, Object> first = list.getFirst();
        assertThat(((Number) first.get("id")).longValue()).isEqualTo(current);
        assertThat(first).containsEntry("customerEmail", email);
        assertThat(first.get("incident").toString()).contains(description);
    }

    @Quando("a operadora {string} confirma a entrega sem código")
    public void operatorConfirms(String operator) {
        assist(operator, "confirm");
    }

    @Quando("a operadora {string} cancela o pedido")
    public void operatorCancels(String operator) {
        assist(operator, "cancel");
    }

    private void assist(String operator, String action) {
        api.login(PEOPLE.get(operator));
        post("/api/assistance/orders/{id}/" + action, current, Map.of("reason", "Cliente ausente"));
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @Entao("esse pedido fica {string}, fechado pela operadora {string}")
    public void closedByAssistance(String expected, String operator) {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, assisted_by, assistance_reason FROM orders WHERE id = ?", current);
        assertThat(row).containsEntry("status", STATUS.get(expected))
                .containsEntry("assisted_by", userId(operator))
                .containsEntry("assistance_reason", "Cliente ausente");
    }

    @E("o cliente recebe o dinheiro de volta")
    public void customerRefunded() {
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM charges WHERE order_id = ? AND type = 'REFUND' AND status = 'ACCEPTED'",
                Integer.class, current)).isEqualTo(1);
    }

    @E("o estafeta {string} deixa de ter o pedido em mãos")
    public void courierIsFree(String courier) {
        listsDeliveries(courier);
        assertThat(deliveries).noneMatch(d -> ((Number) d.get("id")).longValue() == current);
    }

    @Dado("que a cliente {string} deu {int} estrelas à entrega")
    public void rated(String customer, int stars) {
        rates(customer, stars, "");
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @Quando("a cliente {string} dá {int} estrelas à entrega, com o comentário {string}")
    public void rates(String customer, int stars, String comment) {
        api.login(PEOPLE.get(customer));
        post("/api/orders/{id}/rating", current, Map.of("stars", stars, "comment", comment));
    }

    @Entao("a avaliação é recusada com o estado {int}")
    public void ratingRefused(int status) {
        assertThat(api.lastStatus().value()).isEqualTo(status);
    }

    @Entao("o estafeta {string} vê {int} estrelas nessa entrega")
    public void courierSeesStars(String courier, int stars) {
        api.login(PEOPLE.get(courier));
        Map<String, Object> e = api.asCurrent(api.client().get().uri("/api/earnings")).retrieve().body(Api.MAP);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> done = (List<Map<String, Object>>) e.get("deliveries");
        assertThat(done).filteredOn(d -> ((Number) d.get("orderId")).longValue() == current)
                .singleElement().satisfies(d -> assertThat(d).containsEntry("stars", stars));
    }

    @E("a média de avaliações do estafeta {string} inclui essa entrega")
    public void averageIncludesIt(String courier) {
        api.login(PEOPLE.get(courier));
        Map<String, Object> e = api.asCurrent(api.client().get().uri("/api/earnings")).retrieve().body(Api.MAP);
        assertThat(((Number) e.get("ratings")).intValue()).isPositive();
        assertThat(e.get("averageRating")).isNotNull();
    }

    @Dado("que o estafeta {string} recolheu o pedido {string} para uma morada")
    public void pickedUpAddress(String courier, String name) {
        long id = insertAt("Cantina do Crasto", 40.6400, -8.6500, clock.instant());
        jdbc.update("UPDATE orders SET status = 'PICKED_UP', courier_id = ? WHERE id = ?", userId(courier), id);
        orders.put(name, id);
    }

    @Entao("a entrega do pedido {string} leva à entrada do {string}: {string}")
    public void leadsToEntrance(String name, String building, String note) {
        Map<String, Object> b = jdbc.queryForMap(
                "SELECT latitude, longitude, entrance_latitude, entrance_longitude FROM buildings WHERE name = ?", building);
        Map<String, Object> directions = directionsOf(name);
        assertThat(directions).containsEntry("note", note);
        assertThat(((Number) directions.get("latitude")).doubleValue())
                .isEqualTo(((Number) b.get("entrance_latitude")).doubleValue())
                .isNotEqualTo(((Number) b.get("latitude")).doubleValue());
        assertThat(((Number) directions.get("longitude")).doubleValue())
                .isEqualTo(((Number) b.get("entrance_longitude")).doubleValue());
    }

    @Entao("a entrega do pedido {string} leva à morada, sem nota de entrada")
    public void leadsToAddress(String name) {
        Map<String, Object> directions = directionsOf(name);
        assertThat(directions.get("note")).isNull();
        assertThat(((Number) directions.get("latitude")).doubleValue()).isEqualTo(40.6400);
        assertThat(((Number) directions.get("longitude")).doubleValue()).isEqualTo(-8.6500);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> directionsOf(String name) {
        return deliveries.stream()
                .filter(d -> ((Number) d.get("id")).longValue() == orders.get(name))
                .findFirst()
                .map(d -> (Map<String, Object>) d.get("directions"))
                .orElseThrow(() -> new AssertionError("Order " + name + " is not in the courier's deliveries"));
    }

    @Dado("que o pedido {string} está pronto para o edifício {int} às {int}:{int}")
    public void readyForBuilding(String name, int building, int hour, int minute) {
        long id = insert("READY", null, "4821", 1.50);
        Map<String, Object> b = jdbc.queryForMap(
                "SELECT id, name, latitude, longitude FROM buildings WHERE name LIKE ?", "Edifício " + building + " —%");
        Instant at = LocalDate.ofInstant(clock.instant(), LISBON).atTime(hour, minute).atZone(LISBON).toInstant();
        jdbc.update("UPDATE orders SET building_id = ?, building_name = ?, latitude = ?, longitude = ?, deliver_at = ?"
                + " WHERE id = ?", b.get("id"), b.get("name"), b.get("latitude"), b.get("longitude"),
                Timestamp.from(at), id);
        orders.put(name, id);
    }

    @E("o estafeta {string} aceitou o pedido {string} que lhe foi proposto")
    public void acceptsProposed(String courier, String name) {
        isOffered(name, courier);
        post("/api/deliveries/{id}/accept", orders.get(name), null);
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @Dado("que o estafeta {string} aceitou o pedido {string}")
    public void acceptedThroughDispatch(String courier, String name) {
        proposed(name, courier);
        post("/api/deliveries/{id}/accept", orders.get(name), null);
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @E("que o estafeta {string} tem a e-bike {string} em uso e está disponível")
    public void hasBike(String courier, String code) {
        unlock(courier, code);
    }

    @Quando("a gestora {string} devolve o pedido {string} à fila")
    @Quando("a operadora {string} devolve o pedido {string} à fila")
    public void releases(String who, String name) {
        oldPickupTokens.put(name, pickupToken(name));
        api.login(PEOPLE.get(who));
        post("/api/assistance/orders/{id}/release", orders.get(name), null);
    }

    @Entao("a reatribuição é recusada com o estado {int}")
    public void releaseRefused(int status) {
        assertThat(api.lastStatus().value()).isEqualTo(status);
    }

    @E("o estafeta {string} já não tem o pedido {string} em mãos")
    public void noLongerCarries(String courier, String name) {
        listsDeliveries(courier);
        assertThat(deliveries).noneMatch(d -> ((Number) d.get("id")).longValue() == orders.get(name));
    }

    @E("o estafeta {string} aceita o pedido {string}")
    public void accepts(String courier, String name) {
        isOffered(name, courier);
        post("/api/deliveries/{id}/accept", orders.get(name), null);
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @Dado("que o staff entregou o pedido {string} ao estafeta {string}")
    public void handedOver(String name, String courier) {
        jdbc.update("UPDATE orders SET status = 'PICKED_UP', picked_up_at = ? WHERE id = ? AND courier_id = ?",
                Timestamp.from(clock.instant()), orders.get(name), userId(courier));
        assertThat(status(name)).isEqualTo("PICKED_UP");
    }

    @Entao("é proposto ao estafeta {string} o pedido {string}, na mesma viagem que o pedido {string}")
    public void offeredInTheSameTrip(String courier, String name, String with) {
        api.login(PEOPLE.get(courier));
        Map<String, Object> offer = api.asCurrent(api.client().post().uri("/api/deliveries/offer"))
                .retrieve().body(Api.MAP);
        assertThat(((Number) offer.get("orderId")).longValue()).isEqualTo(orders.get(name));
        assertThat(((Number) offer.get("groupsWith")).longValue()).isEqualTo(orders.get(with));
    }

    @Entao("o QR que o estafeta {string} tinha para o pedido {string} é recusado")
    public void oldQrRefused(String courier, String name) {
        post("/api/orders/{id}/pickup", orders.get(name), Map.of("token", oldPickupTokens.get(name)));
        assertThat(api.lastStatus().is4xxClientError()).isTrue();
    }

    private String pickupToken(String name) {
        return jdbc.queryForObject("SELECT pickup_token FROM orders WHERE id = ?", String.class, orders.get(name));
    }

    @Dado("que a cliente {string} deu {word} € de gorjeta ao estafeta")
    public void tipped(String customer, String amount) {
        tips(customer, amount);
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @Quando("a cliente {string} dá {word} € de gorjeta ao estafeta")
    public void tips(String customer, String amount) {
        api.login(PEOPLE.get(customer));
        post("/api/orders/{id}/tip", current, Map.of("amount", new BigDecimal(amount)));
    }

    @Entao("a gorjeta responde com o estado {int}")
    public void tipAnswered(int status) {
        assertThat(api.lastStatus().value()).isEqualTo(status);
    }

    @Entao("foi cobrada uma gorjeta de {word} € no gateway de pagamento")
    public void tipCharged(String amount) {
        assertThat(jdbc.queryForObject(
                "SELECT amount FROM charges WHERE order_id = ? AND type = 'TIP' AND status = 'ACCEPTED'",
                BigDecimal.class, current)).isEqualByComparingTo(amount);
    }

    private BigDecimal earnings(String courier) {
        api.login(PEOPLE.get(courier));
        Map<String, Object> e = api.asCurrent(api.client().get().uri("/api/earnings")).retrieve().body(Api.MAP);
        return new BigDecimal(e.get("total").toString());
    }

    private Map<String, Object> addressAt(double km) {
        Map<String, Object> rules = api.asCurrent(api.client().get().uri("/api/rules/orders")).retrieve().body(Api.MAP);
        double[] p = Geo.pointAtDistanceNorth(((Number) rules.get("campusLatitude")).doubleValue(),
                ((Number) rules.get("campusLongitude")).doubleValue(), km);
        return Map.of("address", "Morada a 1,5 km", "latitude", p[0], "longitude", p[1]);
    }

    /** The courier unlocks the e-bike and switches "disponível" on: ready to be offered orders (SCRUM-44). */
    private void unlock(String courier, String code) {
        api.login(PEOPLE.get(courier));
        ResponseEntity<String> res = api.asCurrent(api.client().post().uri("/api/rentals")
                .body(Map.of("ebikeCode", code))).retrieve().toEntity(String.class);
        assertThat(res.getStatusCode().value()).isEqualTo(201);
        switchAvailability(courier, true);
    }

    private void switchAvailability(String courier, boolean on) {
        api.login(PEOPLE.get(courier));
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().put().uri("/api/couriers/me/availability")
                .body(Map.of("available", on))).retrieve().toEntity(Api.MAP);
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        assertThat(res.getBody()).containsEntry("available", on);
    }

    private void post(String uri, Object id, Object body) {
        var spec = api.client().post().uri(uri, id);
        if (body != null) {
            spec.body(body);
        }
        ResponseEntity<String> res = api.asCurrent(spec).retrieve().toEntity(String.class);
        api.remember(res.getStatusCode(), null);
    }

    private String status(String name) {
        return jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, orders.get(name));
    }

    private long userId(String name) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, PEOPLE.get(name));
    }

    /** A Cantina do Crasto order to Edifício 4, in the given state. */
    /**
     * SCRUM-39: as if telemetry had reported the bike north of the delivery point right after the pickup,
     * and the given seconds had passed since.
     */
    @E("que a e-bike do estafeta {string} foi vista a {int} m do destino do pedido {string} há {int} segundos")
    public void bikeSeenNear(String courier, int metres, String name, int secondsAgo) {
        Map<String, Object> to = jdbc.queryForMap("SELECT latitude, longitude FROM orders WHERE id = ?", orders.get(name));
        double[] p = Geo.pointAtDistanceNorth(((Number) to.get("latitude")).doubleValue(),
                ((Number) to.get("longitude")).doubleValue(), metres / 1000.0);
        int updated = jdbc.update("UPDATE ebikes SET latitude = ?, longitude = ?, last_telemetry_at = ?"
                        + " WHERE id = (SELECT ebike_id FROM rentals WHERE courier_id = ? AND ended_at IS NULL)",
                p[0], p[1], Timestamp.from(clock.instant()), userId(courier));
        assertThat(updated).isEqualTo(1);
        clock.advance(java.time.Duration.ofSeconds(secondsAgo));
    }

    @Quando("a cliente {string} consulta o pedido {string}")
    public void customerReadsOrder(String customer, String name) {
        api.login(PEOPLE.get(customer));
        delivery = api.asCurrent(api.client().get().uri("/api/orders/{id}", orders.get(name))).retrieve().body(Api.MAP);
    }

    @Entao("a cliente vê que o estafeta está a chegar")
    public void customerSeesArriving() {
        assertThat(delivery).containsEntry("courierArriving", true);
    }

    @Entao("a cliente não vê o estafeta a chegar")
    public void customerDoesNotSeeArriving() {
        assertThat(delivery).containsEntry("courierArriving", false);
    }

    private long insert(String status, Long courierId, String code, double fee) {
        return insert("Inês", status, courierId, code, fee);
    }

    private long insert(String customer, String status, Long courierId, String code, double fee) {
        long vendor = jdbc.queryForObject("SELECT id FROM vendors WHERE name = 'Cantina do Crasto'", Long.class);
        Map<String, Object> product = jdbc.queryForMap(
                "SELECT id, name, price FROM products WHERE vendor_id = ? ORDER BY id LIMIT 1", vendor);
        Map<String, Object> building = jdbc.queryForMap(
                "SELECT id, name, latitude, longitude FROM buildings WHERE name = 'Edifício 4 — DETI'");
        Timestamp now = Timestamp.from(clock.instant());
        long id = jdbc.queryForObject("""
                INSERT INTO orders (customer_id, vendor_id, vendor_name, status, location_kind, building_id,
                    building_name, room, latitude, longitude, deliver_at, created_at, items_total, delivery_fee, tip,
                    delivery_code, pickup_token, courier_id)
                VALUES (?, ?, 'Cantina do Crasto', ?, 'CAMPUS', ?, ?, '4.2.15', ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                RETURNING id""", Long.class,
                userId(customer), vendor, status, building.get("id"), building.get("name"), building.get("latitude"),
                building.get("longitude"), now, now, product.get("price"), BigDecimal.valueOf(fee), code,
                "t-" + java.util.UUID.randomUUID().toString().replace("-", ""), courierId);
        jdbc.update("INSERT INTO order_lines (order_id, position, product_id, product_name, unit_price, quantity)"
                + " VALUES (?, 0, ?, ?, ?, 1)", id, product.get("id"), product.get("name"), product.get("price"));
        return id;
    }

    /** A ready address order of {@code vendor}, delivered at the given point and time. */
    private long insertAt(String vendor, double lat, double lon, Instant deliverAt) {
        long vendorId = jdbc.queryForObject("SELECT id FROM vendors WHERE name = ?", Long.class, vendor);
        Map<String, Object> product = jdbc.queryForMap(
                "SELECT id, name, price FROM products WHERE vendor_id = ? ORDER BY id LIMIT 1", vendorId);
        Timestamp now = Timestamp.from(clock.instant());
        long id = jdbc.queryForObject("""
                INSERT INTO orders (customer_id, vendor_id, vendor_name, status, location_kind, address,
                    latitude, longitude, deliver_at, created_at, items_total, delivery_fee, tip,
                    delivery_code, pickup_token)
                VALUES (?, ?, ?, 'READY', 'ADDRESS', 'Rua de Teste, 1', ?, ?, ?, ?, ?, 2.50, 0, '4821', ?)
                RETURNING id""", Long.class,
                userId("Inês"), vendorId, vendor, lat, lon, Timestamp.from(deliverAt), now, product.get("price"),
                "t-" + java.util.UUID.randomUUID().toString().replace("-", ""));
        jdbc.update("INSERT INTO order_lines (order_id, position, product_id, product_name, unit_price, quantity)"
                + " VALUES (?, 0, ?, ?, ?, 1)", id, product.get("id"), product.get("name"), product.get("price"));
        return id;
    }
}
