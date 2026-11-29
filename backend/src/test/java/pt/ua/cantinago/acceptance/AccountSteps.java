package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;

public class AccountSteps {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {};

    @Autowired
    private Api api;

    @Autowired
    private UserAccountRepository users;

    private Set<Role> originalRoles;
    private String changedEmail;

    @Quando("{string} entra com a palavra-passe certa")
    public void logsInWithRightPassword(String email) {
        loginWith(email, Api.DEMO_PASSWORD);
    }

    @Quando("{string} entra com a palavra-passe {string}")
    public void logsInWith(String email, String password) {
        loginWith(email, password);
    }

    @Dado("que {string} entrou na aplicação")
    public void isLoggedIn(String email) {
        api.login(email);
    }

    @Quando("um pedido sem autenticação consulta o seu perfil")
    public void anonymousMe() {
        ResponseEntity<Map<String, Object>> res = api.client().get().uri("/api/users/me").retrieve().toEntity(MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @Quando("consulta a lista de utilizadores")
    public void listsUsers() {
        ResponseEntity<String> res = api.asCurrent(api.client().get().uri("/api/users")).retrieve().toEntity(String.class);
        api.remember(res.getStatusCode(), null);
    }

    @Quando("atribui ao utilizador {string} os papéis {string}")
    public void setsRoles(String email, String roles) {
        UserAccount user = users.findByEmailIgnoreCase(email).orElseThrow();
        originalRoles = user.getRoles();
        changedEmail = email;
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().put()
                        .uri("/api/users/{id}/roles", user.getId())
                        .body(Map.of("roles", parseRoles(roles))))
                .retrieve().toEntity(MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    @Entao("recebe um token com o papel {string}")
    public void receivesTokenWithRole(String role) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        String token = (String) api.lastBody().get("token");
        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        assertThat(payload).contains("\"" + role + "\"");
    }

    @Entao("o pedido é recusado com o estado {int}")
    public void refusedWith(int status) {
        assertThat(api.lastStatus().value()).isEqualTo(status);
    }

    @Entao("o utilizador {string} tem os papéis {string}")
    public void hasRoles(String email, String roles) {
        assertThat(api.lastStatus().value()).isEqualTo(200);
        assertThat(users.findByEmailIgnoreCase(email).orElseThrow().getRoles())
                .containsExactlyInAnyOrderElementsOf(parseRoles(roles).stream().map(Role::valueOf).toList());
        // Put the seed data back for the other scenarios.
        UserAccount user = users.findByEmailIgnoreCase(changedEmail).orElseThrow();
        user.setRoles(originalRoles);
        users.save(user);
    }

    private void loginWith(String email, String password) {
        ResponseEntity<Map<String, Object>> res = api.client().post().uri("/api/auth/login")
                .body(Map.of("email", email, "password", password)).retrieve().toEntity(MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    private static List<String> parseRoles(String roles) {
        return Arrays.stream(roles.split(",")).map(String::trim).collect(Collectors.toList());
    }
}
