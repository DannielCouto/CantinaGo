package pt.ua.cantinago;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;

/**
 * SCRUM-1260: the API documentation is complete and tells the truth about access. Every operation
 * has a summary and a tag; what it calls public opens without a token and the rest answers 401; and
 * the roles it lists are the ones the security rules enforce: any other role gets 403.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"cantinago.mqtt.enabled=false", "cantinago.reservations.expiry-check=3600000",
            "cantinago.demo-password=" + ApiDocsIT.PASSWORD})
@Testcontainers
class ApiDocsIT {

    static final String PASSWORD = "api-docs-it-pw";

    /** One demo account per role (README, "Contas de demonstração"). */
    private static final List<String> DEMO_USERS = List.of("ines@ua.test", "tiago@ua.test", "fernanda@ua.test",
            "marta@ua.test", "sofia@ua.test", "joao@ua.test", "admin@ua.test");

    private static final Set<String> HTTP_METHODS = Set.of("get", "post", "put", "patch", "delete");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @LocalServerPort
    private int port;

    private JsonNode spec;

    private record Op(String method, String path, JsonNode node) {

        boolean isPublic() {
            return node.has("security") && node.get("security").isEmpty();
        }

        List<String> roles() {
            return node.has("x-roles")
                    ? StreamSupport.stream(node.get("x-roles").spliterator(), false).map(JsonNode::asString).toList()
                    : List.of();
        }

        boolean hasRequiredQuery() {
            return node.has("parameters") && StreamSupport.stream(node.get("parameters").spliterator(), false)
                    .anyMatch(p -> "query".equals(p.path("in").asString()) && p.path("required").asBoolean());
        }

        /** The path with sample values: an id that need not exist, a real GBFS file name. */
        String samplePath() {
            return path.replace("{name}", "gbfs").replaceAll("\\{[^}]+}", "1");
        }

        @Override
        public String toString() {
            return method.toUpperCase() + " " + path;
        }
    }

    private record Account(String token, Set<String> roles) {}

    private RestClient client() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(HttpStatusCode::isError, (req, res) -> { })
                .build();
    }

    @BeforeEach
    void loadSpec() {
        spec = client().get().uri("/api/docs/openapi").retrieve().body(JsonNode.class);
    }

    private List<Op> operations() {
        List<Op> ops = new ArrayList<>();
        spec.get("paths").properties().forEach(path -> path.getValue().properties().forEach(method -> {
            if (HTTP_METHODS.contains(method.getKey())) {
                ops.add(new Op(method.getKey(), path.getKey(), method.getValue()));
            }
        }));
        return ops;
    }

    private int status(Op op, String token) {
        RestClient.RequestBodySpec request = client().method(HttpMethod.valueOf(op.method().toUpperCase()))
                .uri(op.samplePath());
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (op.node().has("requestBody")) {
            request.contentType(MediaType.APPLICATION_JSON).body("{}");
        }
        return request.retrieve().toBodilessEntity().getStatusCode().value();
    }

    private Account login(String email) {
        JsonNode res = client().post().uri("/api/auth/login")
                .body(Map.of("email", email, "password", PASSWORD))
                .retrieve().body(JsonNode.class);
        Set<String> roles = new HashSet<>();
        res.get("user").get("roles").forEach(r -> roles.add(r.asString()));
        return new Account(res.get("token").asString(), roles);
    }

    @Test
    void documentationAndSwaggerUiAreOpenWithoutAToken() {
        assertThat(spec.get("openapi").asString()).startsWith("3.");
        assertThat(spec.at("/components/securitySchemes/bearerAuth/scheme").asString()).isEqualTo("bearer");

        JsonNode uiConfig = client().get().uri("/api/docs/openapi/swagger-config").retrieve().body(JsonNode.class);
        assertThat(uiConfig.get("url").asString()).isEqualTo("/api/docs/openapi");
        String page = client().get().uri("/api/docs/swagger-ui/index.html").retrieve().body(String.class);
        assertThat(page).contains("swagger-ui");
    }

    @Test
    void everyOperationHasASummaryAndOneDeclaredTag() {
        Set<String> declared = new HashSet<>();
        spec.get("tags").forEach(t -> {
            assertThat(t.path("description").asString()).as("description of tag %s", t.get("name")).isNotBlank();
            declared.add(t.get("name").asString());
        });
        List<String> missing = new ArrayList<>();
        for (Op op : operations()) {
            if (op.node().path("summary").asString().isBlank()) {
                missing.add(op + ": no summary");
            }
            JsonNode tags = op.node().path("tags");
            if (tags.size() != 1 || !declared.contains(tags.get(0).asString())) {
                missing.add(op + ": tags " + tags);
            }
        }

        assertThat(operations()).hasSizeGreaterThan(80);
        assertThat(missing).as("operations missing documentation").isEmpty();
    }

    /** A success response tells the client what comes back; a 204 says nothing comes back. */
    @Test
    void everyOperationDocumentsItsSuccessResponse() {
        List<String> wrong = new ArrayList<>();
        for (Op op : operations()) {
            JsonNode responses = op.node().path("responses");
            if (responses.propertyNames().stream().noneMatch(code -> code.startsWith("2"))) {
                wrong.add(op + ": no 2xx response");
            }
            if (responses.has("204") && responses.get("204").has("content")) {
                wrong.add(op + ": 204 with a body");
            }
        }

        assertThat(wrong).isEmpty();
    }

    @Test
    void everyErrorResponseIsAProblemDetail() {
        List<String> wrong = new ArrayList<>();
        for (Op op : operations()) {
            op.node().path("responses").properties().forEach(r -> {
                if (r.getKey().matches("[45]\\d\\d")
                        && !r.getValue().at("/content/application~1problem+json/schema/$ref").asString()
                                .equals("#/components/schemas/Problem")) {
                    wrong.add(op + " " + r.getKey());
                }
            });
        }

        assertThat(wrong).isEmpty();
    }

    @Test
    void publicOperationsOpenWithoutATokenAndTheRestAnswer401() {
        Map<String, Integer> wrong = new HashMap<>();
        for (Op op : operations()) {
            int status = status(op, null);
            boolean refused = status == 401 || status == 403;
            if (op.isPublic() == refused) {
                wrong.put(op + (op.isPublic() ? " (documented public)" : " (documented with token)"), status);
            }
        }

        assertThat(operations()).anyMatch(Op::isPublic);
        assertThat(wrong).as("operations whose documented access is not the real one").isEmpty();
    }

    /**
     * Operations with a request body or a required query parameter are left out: Spring reads and
     * validates those before {@code @PreAuthorize} runs, so an empty request is a 400, not a 403.
     */
    @Test
    void documentedRolesAreTheOnlyOnesLetIn() {
        List<Account> accounts = DEMO_USERS.stream().map(this::login).toList();
        Map<String, Integer> wrong = new HashMap<>();
        int checked = 0;
        for (Op op : operations()) {
            List<String> roles = op.roles();
            if (roles.isEmpty() || op.node().has("requestBody") || op.hasRequiredQuery()) {
                continue;
            }
            for (Account account : accounts) {
                if (account.roles().stream().noneMatch(roles::contains)) {
                    checked++;
                    int status = status(op, account.token());
                    if (status != 403) {
                        wrong.put(op + " as " + account.roles() + " (documented " + roles + ")", status);
                    }
                }
            }
        }

        assertThat(checked).isGreaterThan(100);
        assertThat(wrong).as("operations open to a role the documentation leaves out").isEmpty();
    }
}
