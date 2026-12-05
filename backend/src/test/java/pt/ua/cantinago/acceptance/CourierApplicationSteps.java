package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.After;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.cantinago.accounts.domain.CourierApplicationRepository;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;

/** US1.2 (apply to be a courier) and US1.3 (the service manager decides), BR11. */
public class CourierApplicationSteps {

    @Autowired
    private Api api;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private CourierApplicationRepository applications;

    @Autowired
    private JdbcTemplate jdbc;

    /** Users this scenario touched, with their roles before it, to put the seed data back. */
    private final Map<Long, Set<Role>> touched = new HashMap<>();

    @Quando("se candidata a estafeta com o número {string}")
    public void applies(String number) {
        // Before the request, so the application is cleaned up even if a later step fails.
        if (api.currentEmail() != null) {
            touch(api.currentEmail());
        }
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post().uri("/api/courier-applications")
                .body(Map.of("studentNumber", number))).retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @Dado("que {string} se candidatou a estafeta")
    public void hasApplied(String email) {
        api.login(email);
        applies("104512");
        assertThat(api.lastStatus().value()).isEqualTo(201);
    }

    @Entao("a sua candidatura está {string}")
    public void ownApplicationIs(String status) {
        assertThat(api.lastStatus().value()).isEqualTo(201);
        assertThat(api.lastBody()).containsEntry("status", status);
    }

    @Quando("{string} procura um pedido para entregar")
    public void looksForAnOrder(String email) {
        api.login(email);
        ResponseEntity<String> res = api.asCurrent(api.client().post().uri("/api/deliveries/offer"))
                .retrieve().toEntity(String.class);
        api.remember(res.getStatusCode(), null);
    }

    @Quando("aprova a candidatura de {string} com a formação de segurança concluída")
    public void approvesWithTraining(String email) {
        decide(email, "approve", Map.of("safetyTrainingDone", true));
    }

    @Quando("aprova a candidatura de {string} sem a formação de segurança")
    public void approvesWithoutTraining(String email) {
        decide(email, "approve", Map.of("safetyTrainingDone", false));
    }

    @Quando("recusa a candidatura de {string} com o motivo {string}")
    public void rejects(String email, String reason) {
        decide(email, "reject", Map.of("reason", reason));
    }

    @E("{string} consulta a sua candidatura")
    public void checksOwnApplication(String email) {
        api.login(email);
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().get().uri("/api/courier-applications/mine"))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @Entao("{string} tem o papel {string}")
    public void hasRole(String email, String role) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        assertThat(users.findByEmailIgnoreCase(email).orElseThrow().getRoles()).contains(Role.valueOf(role));
    }

    /** The courier endpoints let them in; the answer itself (an offer or none) depends on the fleet. */
    @Entao("o pedido não é recusado por falta de permissão")
    public void notForbidden() {
        assertThat(api.lastStatus().value()).isNotIn(401, 403);
    }

    @Entao("a candidatura está {string} com o motivo {string}")
    public void applicationIs(String status, String reason) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        assertThat(api.lastBody()).containsEntry("status", status).containsEntry("rejectionReason", reason);
    }

    @After
    public void putSeedDataBack() {
        touched.forEach((id, roles) -> {
            jdbc.update("DELETE FROM courier_applications WHERE user_id = ?", id);
            UserAccount user = users.findById(id).orElseThrow();
            user.setRoles(roles);
            users.save(user);
        });
        touched.clear();
    }

    private void decide(String email, String action, Map<String, Object> body) {
        long userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        long id = applications.findFirstByUserIdOrderByAppliedAtDesc(userId).orElseThrow().getId();
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post()
                .uri("/api/courier-applications/{id}/" + action, id).body(body)).retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    private void touch(String email) {
        UserAccount user = users.findByEmailIgnoreCase(email).orElseThrow();
        touched.putIfAbsent(user.getId(), user.getRoles());
    }
}
