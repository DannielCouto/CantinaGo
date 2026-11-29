package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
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
