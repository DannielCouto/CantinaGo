package pt.ua.cantinago.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;

/** SCRUM-1133: the manager creates accounts for the operational roles; the administrator also in bulk. */
public class AccountCreationSteps {

    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST =
            new ParameterizedTypeReference<>() {};
    private static final String NEW_PASSWORD = "first-login-pw";

    @Autowired
    private Api api;

    @Autowired
    private UserAccountRepository users;

    private List<Map<String, Object>> listed;
    private Object imported;

    @Quando("cria a conta {string} com os papéis {string}")
    @Dado("criou a conta {string} com os papéis {string}")
    public void createsAccount(String email, String roles) {
        create(email, NEW_PASSWORD, roles);
    }

    @Quando("cria a conta {string} com a palavra-passe {string}")
    public void createsAccountWithPassword(String email, String password) {
        create(email, password, "STAFF");
    }

    @Quando("consulta as contas que criou")
    public void listsCreatedAccounts() {
        ResponseEntity<List<Map<String, Object>>> res =
                api.asCurrent(api.client().get().uri("/api/users/created")).retrieve().toEntity(LIST);
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        listed = res.getBody();
    }

    @Entao("a conta é criada com os papéis {string}")
    public void accountCreatedWithRoles(String roles) {
        assertThat(api.lastStatus().value()).isEqualTo(201);
        assertThat(api.lastBody().get("roles")).asInstanceOf(InstanceOfAssertFactories.list(String.class))
                .containsExactlyInAnyOrderElementsOf(parse(roles));
        String email = (String) api.lastBody().get("email");
        assertThat(users.findByEmailIgnoreCase(email).orElseThrow().getRoles())
                .containsExactlyInAnyOrderElementsOf(parse(roles).stream().map(Role::valueOf).toList());
    }

    @E("{string} consegue entrar com a palavra-passe definida")
    public void canLogInWithThePassword(String email) {
        ResponseEntity<Map<String, Object>> res = api.client().post().uri("/api/auth/login")
                .body(Map.of("email", email, "password", NEW_PASSWORD)).retrieve().toEntity(Api.MAP);
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        assertThat(res.getBody()).containsKey("token");
    }

    @E("a conta {string} não existe")
    public void accountDoesNotExist(String email) {
        assertThat(users.findByEmailIgnoreCase(email)).isEmpty();
    }

    @Entao("a lista tem a conta {string}")
    public void listHas(String email) {
        assertThat(listed).extracting(a -> a.get("email")).contains(email);
    }

    @E("a lista não tem a conta {string}")
    public void listHasNot(String email) {
        assertThat(listed).extracting(a -> a.get("email")).doesNotContain(email);
    }

    @Quando("carrega o ficheiro de contas")
    public void uploadsAccountsFile(String csv) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(csv.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "contas.csv";
            }
        });
        ResponseEntity<Object> res = api.asCurrent(api.client().post().uri("/api/users/import")
                        .contentType(MediaType.MULTIPART_FORM_DATA).body(form))
                .retrieve().toEntity(Object.class);
        api.remember(res.getStatusCode(), null);
        imported = res.getBody();
    }

    @Entao("são criadas {int} contas")
    public void accountsCreated(int count) {
        assertThat(api.lastStatus().value()).isEqualTo(201);
        assertThat(imported).asInstanceOf(InstanceOfAssertFactories.LIST).hasSize(count);
    }

    @E("{string} tem os papéis {string}")
    public void hasRoles(String email, String roles) {
        assertThat(users.findByEmailIgnoreCase(email).orElseThrow().getRoles())
                .containsExactlyInAnyOrderElementsOf(parse(roles).stream().map(Role::valueOf).toList());
    }

    @E("{string} consegue entrar com a palavra-passe {string}")
    public void canLogInWith(String email, String password) {
        ResponseEntity<Map<String, Object>> res = api.client().post().uri("/api/auth/login")
                .body(Map.of("email", email, "password", password)).retrieve().toEntity(Api.MAP);
        assertThat(res.getStatusCode().value()).isEqualTo(200);
    }

    @E("a importação indica o erro {string} na linha {int}")
    public void importReportsError(String code, int line) {
        assertThat(imported).asInstanceOf(InstanceOfAssertFactories.MAP).extractingByKey("errors")
                .asInstanceOf(InstanceOfAssertFactories.list(Map.class))
                .anySatisfy(e -> {
                    assertThat(e.get("line")).isEqualTo(line);
                    assertThat(e.get("code")).isEqualTo(code);
                });
    }

    private void create(String email, String password, String roles) {
        ResponseEntity<Map<String, Object>> res = api.asCurrent(api.client().post().uri("/api/users")
                        .body(Map.of("name", "Conta Nova", "email", email, "password", password,
                                "roles", parse(roles))))
                .retrieve().toEntity(Api.MAP);
        api.remember(res.getStatusCode(), res.getBody());
    }

    private static List<String> parse(String roles) {
        return Arrays.stream(roles.split(",")).map(String::trim).toList();
    }
}
