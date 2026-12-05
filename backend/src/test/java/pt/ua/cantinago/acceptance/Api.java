package pt.ua.cantinago.acceptance;

import io.cucumber.spring.ScenarioScope;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** State shared by the step classes of one scenario: who is logged in and the last response. */
@Component
@ScenarioScope
public class Api {

    static final String DEMO_PASSWORD = "acceptance-pw";
    static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {};

    @LocalServerPort
    private int port;

    private final Map<String, String> tokens = new HashMap<>();
    private String current;
    private HttpStatusCode lastStatus;
    private Map<String, Object> lastBody;

    public RestClient client() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(HttpStatusCode::isError, (req, res) -> { })
                .build();
    }

    /** Logs in and remembers the token as the current user's. */
    @SuppressWarnings("unchecked")
    public String login(String email) {
        Map<String, Object> body = client().post().uri("/api/auth/login")
                .body(Map.of("email", email, "password", DEMO_PASSWORD))
                .retrieve().body(Map.class);
        String token = (String) body.get("token");
        tokens.put(email, token);
        current = email;
        return token;
    }

    public RestClient.RequestHeadersSpec<?> asCurrent(RestClient.RequestHeadersSpec<?> spec) {
        return current == null ? spec : spec.header("Authorization", "Bearer " + tokens.get(current));
    }

    /** The email of the user logged in last, or null before any login. */
    public String currentEmail() {
        return current;
    }

    public String currentToken() {
        return tokens.get(current);
    }

    public void remember(HttpStatusCode status, Map<String, Object> body) {
        this.lastStatus = status;
        this.lastBody = body;
    }

    public HttpStatusCode lastStatus() {
        return lastStatus;
    }

    public Map<String, Object> lastBody() {
        return lastBody;
    }
}
