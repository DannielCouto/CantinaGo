package pt.ua.cantinago;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.method.HandlerMethod;

/** SCRUM-1260: what the documentation adds to every operation: access, roles and common errors. */
class OpenApiConfigTest {

    @PreAuthorize("hasRole('COURIER')")
    static class CourierOnly {

        public void inherits() {}

        @PreAuthorize("hasAnyRole('OPERATOR', 'MANAGER')")
        public void overrides() {}
    }

    static class Mixed {

        @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
        public void preAuthorize() {}

        @ApiRoles({"ADMIN", "MANAGER"})
        public void urlRule() {}

        public void anyone() {}
    }

    private static HandlerMethod handler(Class<?> type, String method) throws ReflectiveOperationException {
        return new HandlerMethod(type.getDeclaredConstructor().newInstance(), type.getMethod(method));
    }

    private static Operation operation() {
        return new Operation().responses(new ApiResponses().addApiResponse("200", new ApiResponse().description("OK")));
    }

    private static Operation publicOperation() {
        Operation op = operation();
        op.setSecurity(new ArrayList<>());
        return op;
    }

    @Test
    void rolesComeFromThePreAuthorizeOfTheMethod() throws Exception {
        assertThat(OpenApiConfig.roles(handler(Mixed.class, "preAuthorize"))).containsExactly("MANAGER", "ADMIN");
    }

    @Test
    void methodPreAuthorizeOverridesTheClassOne() throws Exception {
        assertThat(OpenApiConfig.roles(handler(CourierOnly.class, "overrides"))).containsExactly("OPERATOR", "MANAGER");
        assertThat(OpenApiConfig.roles(handler(CourierOnly.class, "inherits"))).containsExactly("COURIER");
    }

    @Test
    void rolesEnforcedByUrlRulesComeFromApiRoles() throws Exception {
        assertThat(OpenApiConfig.roles(handler(Mixed.class, "urlRule"))).containsExactly("ADMIN", "MANAGER");
    }

    @Test
    void noAnnotationMeansNoRoles() throws Exception {
        assertThat(OpenApiConfig.roles(handler(Mixed.class, "anyone"))).isEmpty();
    }

    @Test
    void securedOperationNeedsTheBearerTokenAndMayAnswer401And403() throws Exception {
        Operation op = operation();

        OpenApiConfig.customize(op, handler(CourierOnly.class, "inherits"));

        assertThat(op.getSecurity()).singleElement().satisfies(s -> assertThat(s).containsKey(OpenApiConfig.BEARER));
        assertThat(op.getResponses()).containsKeys("200", "401", "403").doesNotContainKeys("400", "404");
        assertThat(op.getExtensions()).containsEntry(OpenApiConfig.ROLES_EXTENSION, List.of("COURIER"));
        assertThat(op.getDescription()).isEqualTo("**Papéis:** `COURIER`.");
    }

    @Test
    void anySignedInUserMayAnswer401ButNot403() throws Exception {
        Operation op = operation().description("Os dados do utilizador.");

        OpenApiConfig.customize(op, handler(Mixed.class, "anyone"));

        assertThat(op.getResponses()).containsKeys("401").doesNotContainKey("403");
        assertThat(op.getExtensions()).isNull();
        assertThat(op.getDescription())
                .isEqualTo("Os dados do utilizador.\n\n**Acesso:** qualquer utilizador autenticado.");
    }

    @Test
    void publicOperationKeepsNoSecurityAndNo401() throws Exception {
        Operation op = publicOperation();

        OpenApiConfig.customize(op, handler(Mixed.class, "anyone"));

        assertThat(op.getSecurity()).isEmpty();
        assertThat(op.getResponses()).doesNotContainKeys("401", "403");
        assertThat(op.getDescription()).isEqualTo("**Acesso:** público, sem token.");
    }

    @Test
    void inputMayAnswer400AndAPathParameter404() throws Exception {
        Operation op = publicOperation()
                .addParametersItem(new Parameter().in("path").name("id"))
                .requestBody(new RequestBody());

        OpenApiConfig.customize(op, handler(Mixed.class, "anyone"));

        assertThat(op.getResponses()).containsKeys("400", "404");
    }

    @Test
    void queryParameterMayAnswer400ButNot404() throws Exception {
        Operation op = publicOperation().addParametersItem(new Parameter().in("query").name("date"));

        OpenApiConfig.customize(op, handler(Mixed.class, "anyone"));

        assertThat(op.getResponses()).containsKey("400").doesNotContainKey("404");
    }

    @Test
    void declaredErrorKeepsItsDescriptionAndBecomesAProblemDetail() throws Exception {
        Operation op = operation();
        op.getResponses().addApiResponse("409", new ApiResponse().description("A estação está cheia (BR3)"));

        OpenApiConfig.customize(op, handler(CourierOnly.class, "inherits"));

        ApiResponse conflict = op.getResponses().get("409");
        assertThat(conflict.getDescription()).isEqualTo("A estação está cheia (BR3)");
        assertThat(conflict.getContent()).containsOnlyKeys(OpenApiConfig.PROBLEM_JSON);
        assertThat(conflict.getContent().get(OpenApiConfig.PROBLEM_JSON).getSchema().get$ref())
                .isEqualTo("#/components/schemas/Problem");
        assertThat(op.getResponses().get("200").getContent()).isNull();
    }

    @Test
    void noContentResponseHasNoBody() throws Exception {
        Operation op = operation();
        op.getResponses().addApiResponse("204", new ApiResponse().description("Nada")
                .content(new Content().addMediaType("application/json", new MediaType().schema(new StringSchema()))));

        OpenApiConfig.customize(op, handler(Mixed.class, "anyone"));

        assertThat(op.getResponses().get("204").getContent()).isNull();
    }

    @Test
    void responsesAreListedByCode() throws Exception {
        Operation op = operation();
        op.getResponses().addApiResponse("409", new ApiResponse().description("Conflito"));
        op.getResponses().addApiResponse("201", new ApiResponse().description("Criado"));

        OpenApiConfig.customize(op, handler(CourierOnly.class, "inherits"));

        assertThat(op.getResponses().keySet()).containsExactly("200", "201", "401", "403", "409");
    }

    @Test
    void jsonPartOfAMultipartIsSentAsJson() throws Exception {
        ObjectSchema form = new ObjectSchema();
        form.setProperties(Map.of("report", new Schema<>().$ref("#/components/schemas/ReportRequest"),
                "photo", new StringSchema().format("binary")));
        Operation op = operation().requestBody(new RequestBody().content(
                new Content().addMediaType("multipart/form-data", new MediaType().schema(form))));

        OpenApiConfig.customize(op, handler(Mixed.class, "anyone"));

        MediaType multipart = op.getRequestBody().getContent().get("multipart/form-data");
        assertThat(multipart.getEncoding()).containsOnlyKeys("report");
        assertThat(multipart.getEncoding().get("report").getContentType()).isEqualTo("application/json");
    }
}
