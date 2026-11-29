package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;
import pt.ua.cantinago.fleet.domain.EBikeRepository;
import pt.ua.cantinago.rentals.RentalService;
import pt.ua.cantinago.rentals.domain.ReservationRepository;
import pt.ua.cantinago.rentals.domain.ReservationStatus;

public class RentalSteps {

    private static final Map<String, String> COURIERS = Map.of(
            "Tiago", "tiago@ua.test",
            "Estafeta 2", "estafeta2@ua.test");

    private Map<String, Object> lastRental;

    @Autowired
    private Api api;

    @Autowired
    private TestClock clock;

    @Autowired
    private RentalService rentals;

    @Autowired
    private ReservationRepository reservations;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private EBikeRepository ebikes;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SwitchablePaymentGateway gateway;

    private Long reservationId;

    @Dado("que o estafeta {string} está aprovado")
    public void courierIsApproved(String name) {
        assertThat(users.findByEmailIgnoreCase(email(name)).orElseThrow().hasRole(Role.COURIER)).isTrue();
    }

    @Quando("o estafeta {string} tenta reservar a e-bike {string}")
    public void triesToReserve(String name, String code) {
        api.login(email(name));
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post().uri("/api/reservations")
                .body(Map.of("ebikeCode", code))).retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
        if (res.getStatusCode().value() == 201) {
            reservationId = ((Number) res.getBody().get("id")).longValue();
        }
    }

    @Dado("que o estafeta {string} reservou a e-bike {string}")
    public void hasReserved(String name, String code) {
        triesToReserve(name, code);
        assertThat(api.lastStatus().value()).isEqualTo(201);
    }

    @Quando("o estafeta {string} desbloqueia a e-bike {string}")
    public void unlocks(String name, String code) {
        api.login(email(name));
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post().uri("/api/rentals")
                .body(Map.of("ebikeCode", code))).retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @Dado("que o estafeta {string} tem a e-bike {string} em uso")
    public void hasInUse(String name, String code) {
        unlocks(name, code);
        assertThat(api.lastStatus().value()).isEqualTo(201);
    }

    @Dado("que a estação {string} tem {int} de {int} posições ocupadas")
    public void stationHasOccupied(String name, int occupied, int capacity) {
        assertThat(jdbc.queryForObject("SELECT capacity FROM stations WHERE name = ?", Integer.class, name))
                .isEqualTo(capacity);
        stationHasBikes(name, occupied);
    }

    /** Moves docked bikes between stations until the station has exactly {@code count}. */
    @Dado("que a estação {string} tem {int} e-bikes")
    public void stationHasBikes(String name, int count) {
        long id = jdbc.queryForObject("SELECT id FROM stations WHERE name = ?", Long.class, name);
        int now = docked(id);
        List<Long> movable = now < count
                ? jdbc.queryForList("SELECT id FROM ebikes WHERE station_id <> ? AND status = 'AVAILABLE' ORDER BY id",
                        Long.class, id)
                : jdbc.queryForList("SELECT id FROM ebikes WHERE station_id = ? ORDER BY id", Long.class, id);
        long elsewhere = jdbc.queryForObject("SELECT id FROM stations WHERE id <> ? ORDER BY id LIMIT 1", Long.class, id);
        for (int i = 0; docked(id) != count; i++) {
            jdbc.update("UPDATE ebikes SET station_id = ? WHERE id = ?", now < count ? id : elsewhere, movable.get(i));
        }
    }

    @Quando("o estafeta {string} devolve a e-bike na estação {string}")
    public void returnsAt(String name, String station) {
        api.login(email(name));
        Map<String, Object> active = api.asCurrent(api.client().get().uri("/api/rentals/active"))
                .retrieve().body(Api.MAP);
        long stationId = jdbc.queryForObject("SELECT id FROM stations WHERE name = ?", Long.class, station);
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().patch()
                        .uri("/api/rentals/{id}", ((Number) active.get("id")).longValue())
                        .body(Map.of("endStationId", stationId)))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @Quando("o estafeta {string} devolve a e-bike ao fim de {int} minutos")
    public void returnsAfter(String name, int minutes) {
        clock.advance(Duration.ofMinutes(minutes));
        returnsAt(name, "Biblioteca");
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @Entao("a devolução é aceite")
    public void returnAccepted() {
        assertThat(api.lastStatus().value()).isEqualTo(200);
    }

    @Entao("a devolução é recusada")
    public void returnRefused() {
        assertThat(api.lastStatus().value()).isEqualTo(409);
    }

    @E("a estação {string} deixa de aceitar devoluções até ter menos de {int} e-bikes")
    public void refusesReturnsUntilBelow(String station, int capacity) {
        long id = jdbc.queryForObject("SELECT id FROM stations WHERE name = ?", Long.class, station);
        returnsAt("Tiago", station);
        assertThat(api.lastStatus().value()).isEqualTo(409);
        stationHasBikes(station, capacity - 1);
        returnsAt("Tiago", station);
        assertThat(api.lastStatus().value()).isEqualTo(200);
        assertThat(docked(id)).isEqualTo(capacity);
    }

    @Dado("que o gateway de pagamento recusa as cobranças")
    public void gatewayDeclines() {
        gateway.decline(true);
    }

    @E("foi cobrado um depósito de {int} € no gateway de pagamento")
    public void depositCharged(int amount) {
        assertThat(api.lastBody().get("deposit")).isNotNull();
        assertThat(new BigDecimal(api.lastBody().get("deposit").toString())).isEqualByComparingTo(String.valueOf(amount));
    }

    @Entao("o depósito de {int} € é devolvido")
    public void depositRefunded(int amount) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        assertThat(new BigDecimal(api.lastBody().get("depositRefunded").toString()))
                .isEqualByComparingTo(String.valueOf(amount));
    }

    /** {word}, not {bigdecimal}: with "# language: pt" Cucumber would read "0.50" as fifty. */
    @Entao("é cobrado um overtime de {word} €")
    public void overtimeCharged(String value) {
        BigDecimal amount = new BigDecimal(value);
        Object overtime = api.lastBody().get("overtime");
        BigDecimal charged = overtime == null ? BigDecimal.ZERO : new BigDecimal(overtime.toString());
        assertThat(charged).isEqualByComparingTo(amount);
    }

    @Entao("o desbloqueio é recusado por falta de pagamento")
    public void unlockRefusedForPayment() {
        assertThat(api.lastStatus().value()).isEqualTo(402);
    }

    @Entao("o uso do estafeta {string} mantém o limite de {int} minutos")
    public void keepsLimit(String name, int minutes) {
        api.login(email(name));
        Map<String, Object> active = api.asCurrent(api.client().get().uri("/api/rentals/active"))
                .retrieve().body(Api.MAP);
        assertThat(active.get("maxRentalMinutes")).isEqualTo(minutes);
    }

    @E("os usos iniciados a seguir têm o limite de {int} minutos")
    public void newRentalsHaveLimit(int minutes) {
        unlocks("Estafeta 2", "EB-08");
        assertThat(api.lastStatus().value()).isEqualTo(201);
        assertThat(api.lastBody().get("maxRentalMinutes")).isEqualTo(minutes);
    }

    private int docked(long stationId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM ebikes WHERE station_id = ? AND status <> 'RETIRED'", Integer.class, stationId);
    }

    @Quando("o estafeta {string} reporta a avaria {string}")
    public void reportsFault(String name, String description) {
        api.login(email(name));
        Map<String, Object> active = api.asCurrent(api.client().get().uri("/api/rentals/active"))
                .retrieve().body(Api.MAP);
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post()
                        .uri("/api/rentals/{id}/fault", ((Number) active.get("id")).longValue())
                        .body(Map.of("description", description)))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
        lastRental = res.getBody();
    }

    @Entao("o uso é cancelado sem overtime e com o depósito devolvido")
    public void cancelledAtNoCost() {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        assertThat(lastRental.get("status")).isEqualTo("CANCELLED");
        assertThat(lastRental.get("overtime")).isNull();
        assertThat(new BigDecimal(lastRental.get("depositRefunded").toString())).isEqualByComparingTo("10");
    }

    @Entao("a reserva é cancelada pela manutenção")
    public void reservationCancelledByMaintenance() {
        assertThat(reservations.findById(reservationId).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.CANCELLED);
    }

    @E("o estafeta {string} consegue reservar a e-bike {string}")
    public void canReserve(String name, String code) {
        triesToReserve(name, code);
        assertThat(api.lastStatus().value()).isEqualTo(201);
    }

    @Quando("passam {int} minutos sem que o uso comece")
    public void minutesPass(int minutes) {
        clock.advance(Duration.ofMinutes(minutes));
        rentals.expireReservations(); // what the scheduled job does every 30 s
    }

    @Entao("a reserva é aceite")
    public void reservationAccepted() {
        assertThat(api.lastStatus().value()).isEqualTo(201);
    }

    @Entao("a reserva é recusada")
    public void reservationRefused() {
        assertThat(api.lastStatus().value()).isEqualTo(409);
    }

    @Entao("a reserva é cancelada")
    public void reservationCancelled() {
        assertThat(reservations.findById(reservationId).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.EXPIRED);
    }

    @Entao("o desbloqueio é recusado")
    public void unlockRefused() {
        assertThat(api.lastStatus().value()).isEqualTo(409);
    }

    @E("a e-bike {string} fica {string}")
    public void bikeIs(String code, String status) {
        assertThat(ebikes.findByCode(code).orElseThrow().getStatus()).isEqualTo(FleetSteps.STATUS.get(status));
    }

    private static String email(String name) {
        return COURIERS.get(name);
    }
}
