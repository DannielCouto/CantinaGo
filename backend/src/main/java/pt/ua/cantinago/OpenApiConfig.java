package pt.ua.cantinago;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.Encoding;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.method.HandlerMethod;

/**
 * SCRUM-1260: the OpenAPI 3 description of the REST API ({@code /api/docs/openapi}) and Swagger UI
 * ({@code /api/docs/swagger-ui.html}). Texts are in Portuguese, like the rest of the documentation.
 *
 * <p>Besides what springdoc infers from the code, every operation gets here: its security (the JWT
 * bearer token, unless it is marked public with an empty {@code @SecurityRequirements}), the roles that
 * may call it (from {@code @PreAuthorize} or {@link ApiRoles}) and the error responses that apply to
 * all endpoints alike. Every error response is an RFC 9457 problem detail.
 */
@Configuration
public class OpenApiConfig {

    static final String BEARER = "bearerAuth";
    static final String PROBLEM = "Problem";
    static final String PROBLEM_JSON = "application/problem+json";
    /** Machine-readable copy of the roles shown in the description; read by {@code ApiDocsIT}. */
    static final String ROLES_EXTENSION = "x-roles";

    private static final Pattern QUOTED_ROLE = Pattern.compile("'([A-Z_]+)'");

    private static final String DESCRIPTION = """
            API REST do CantinaGo: entrega de refeições na Universidade de Aveiro por estafetas \
            estudantes, com a frota de e-bikes da UA.

            **Autenticação.** Obter um token com `POST /api/auth/login` (contas de demonstração no \
            README) e carregar em **Authorize**, colando só o token, sem `Bearer`. As operações sem \
            cadeado são públicas.

            **Papéis.** Cada operação indica os papéis que a podem chamar (`CUSTOMER`, `COURIER`, \
            `STAFF`, `MANAGER`, `OPERATOR`, `TECHNICIAN`, `ADMIN`). Um token válido com outro papel \
            recebe 403.

            **Erros.** Todos os erros são *problem details* (RFC 9457, `application/problem+json`), \
            com `type`, `title`, `status` e `detail`.

            **Referências.** As chaves US*, BR* e SCRUM-* remetem para o relatório Product Specs e \
            para o Jira.""";

    @Bean
    OpenAPI cantinaGoOpenApi() {
        String version = Optional.ofNullable(OpenApiConfig.class.getPackage().getImplementationVersion())
                .orElse("dev");
        return new OpenAPI()
                .info(new Info().title("CantinaGo API").version(version).description(DESCRIPTION))
                // Relative, so "Try it out" uses whatever address the page was opened at (Nginx or :8080).
                .servers(List.of(new Server().url("/").description("Este servidor")))
                .components(new Components()
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Token devolvido por POST /api/auth/login"))
                        .addSchemas(PROBLEM, problemSchema()));
    }

    /** Sorts the paths, so the description reads the same on every start and diffs stay small. */
    @Bean
    OpenApiCustomizer sortedPaths() {
        return openApi -> {
            if (openApi.getPaths() != null) {
                Paths sorted = new Paths();
                new TreeMap<>(openApi.getPaths()).forEach(sorted::addPathItem);
                openApi.setPaths(sorted);
            }
        };
    }

    @Bean
    OperationCustomizer accessAndErrors() {
        return (operation, handler) -> {
            customize(operation, handler);
            return operation;
        };
    }

    static void customize(Operation operation, HandlerMethod handler) {
        boolean open = operation.getSecurity() != null && operation.getSecurity().isEmpty();
        if (!open) {
            operation.setSecurity(List.of(new SecurityRequirement().addList(BEARER)));
        }
        List<String> roles = roles(handler);
        if (!roles.isEmpty()) {
            operation.addExtension(ROLES_EXTENSION, roles);
        }
        operation.setDescription(withAccess(operation.getDescription(), open, roles));

        ApiResponses responses = operation.getResponses() != null ? operation.getResponses() : new ApiResponses();
        boolean hasInput = operation.getRequestBody() != null
                || (operation.getParameters() != null && !operation.getParameters().isEmpty());
        if (hasInput) {
            responses.putIfAbsent("400", new ApiResponse().description("Pedido inválido (formato ou validação)"));
        }
        if (!open) {
            responses.putIfAbsent("401", new ApiResponse().description("Sem token, ou token inválido ou expirado"));
        }
        if (!roles.isEmpty()) {
            responses.putIfAbsent("403", new ApiResponse().description("O papel do utilizador não tem acesso"));
        }
        if (hasPathParameter(operation)) {
            responses.putIfAbsent("404", new ApiResponse().description("Recurso não encontrado"));
        }
        responses.forEach((code, response) -> {
            if (code.equals("204")) {
                response.setContent(null);
            } else if (code.startsWith("4") || code.startsWith("5")) {
                response.setContent(new Content().addMediaType(PROBLEM_JSON,
                        new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM))));
            }
        });
        operation.setResponses(sortedByCode(responses));
        jsonPartsOfMultipart(operation);
    }

    /**
     * A {@code @RequestPart} object travels as JSON; without saying so, Swagger UI sends it as plain
     * text and Spring answers 415.
     */
    private static void jsonPartsOfMultipart(Operation operation) {
        if (operation.getRequestBody() == null || operation.getRequestBody().getContent() == null) {
            return;
        }
        MediaType multipart = operation.getRequestBody().getContent().get("multipart/form-data");
        if (multipart == null || multipart.getSchema() == null || multipart.getSchema().getProperties() == null) {
            return;
        }
        Map<String, Schema> parts = multipart.getSchema().getProperties();
        parts.forEach((String name, Schema part) -> {
            if (part.get$ref() != null) {
                multipart.addEncoding(name, new Encoding().contentType("application/json"));
            }
        });
    }

    /**
     * The roles from {@code @PreAuthorize} on the method, else on the class ({@code hasRole('X')} and
     * {@code hasAnyRole('X', 'Y')}), else from {@link ApiRoles}. Empty: any signed-in user, or public.
     */
    static List<String> roles(HandlerMethod handler) {
        PreAuthorize pre = Optional.ofNullable(handler.getMethodAnnotation(PreAuthorize.class))
                .orElseGet(() -> AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), PreAuthorize.class));
        if (pre != null) {
            List<String> roles = new ArrayList<>();
            Matcher m = QUOTED_ROLE.matcher(pre.value());
            while (m.find()) {
                roles.add(m.group(1));
            }
            return roles;
        }
        ApiRoles documented = Optional.ofNullable(handler.getMethodAnnotation(ApiRoles.class))
                .orElseGet(() -> AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), ApiRoles.class));
        return documented == null ? List.of() : Arrays.asList(documented.value());
    }

    static String withAccess(String description, boolean open, List<String> roles) {
        String access;
        if (open) {
            access = "**Acesso:** público, sem token.";
        } else if (roles.isEmpty()) {
            access = "**Acesso:** qualquer utilizador autenticado.";
        } else {
            access = "**Papéis:** " + String.join(", ", roles.stream().map(r -> "`" + r + "`").toList()) + ".";
        }
        return description == null || description.isBlank() ? access : description + "\n\n" + access;
    }

    private static boolean hasPathParameter(Operation operation) {
        return operation.getParameters() != null
                && operation.getParameters().stream().anyMatch(p -> "path".equals(p.getIn()));
    }

    private static ApiResponses sortedByCode(ApiResponses responses) {
        ApiResponses sorted = new ApiResponses();
        new TreeMap<>(responses).forEach(sorted::addApiResponse);
        sorted.setExtensions(responses.getExtensions());
        return sorted;
    }

    private static Schema<?> problemSchema() {
        Map<String, Schema> properties = new TreeMap<>();
        properties.put("type", new StringSchema().format("uri").example("about:blank")
                .description("URI do tipo de problema"));
        properties.put("title", new StringSchema().example("Conflict").description("Resumo do tipo de problema"));
        properties.put("status", new IntegerSchema().example(409).description("Código HTTP"));
        properties.put("detail", new StringSchema().example("Station is full")
                .description("Explicação desta ocorrência"));
        properties.put("instance", new StringSchema().format("uri").example("/api/rentals/42")
                .description("Pedido onde ocorreu"));
        ObjectSchema schema = new ObjectSchema();
        schema.setProperties(properties);
        schema.setDescription("Erro como problem detail (RFC 9457)");
        return schema;
    }
}
