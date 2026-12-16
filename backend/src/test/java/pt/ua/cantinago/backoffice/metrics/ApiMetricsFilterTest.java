package pt.ua.cantinago.backoffice.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

/** US11.4: every API request is timed and counted under its Spring route. */
class ApiMetricsFilterTest {

    private final ApiMetrics metrics = new ApiMetrics();
    private final ApiMetricsFilter filter = new ApiMetricsFilter(metrics);

    private static EndpointStats route(ApiStats stats, String method, String path) {
        return stats.endpoints().stream()
                .filter(e -> e.method().equals(method) && e.path().equals(path))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void recordsMethodRouteAndStatus() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/stations/4/ebikes");
        FilterChain chain = (rq, rs) -> {
            rq.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/stations/{id}/ebikes");
            ((MockHttpServletResponse) rs).setStatus(200);
        };

        filter.doFilter(req, new MockHttpServletResponse(), chain);

        assertThat(route(metrics.snapshot(), "GET", "/api/stations/{id}/ebikes").requests()).isEqualTo(1);
    }

    @Test
    void withoutRouteGoesToOutros() throws Exception {
        FilterChain chain = (rq, rs) -> ((MockHttpServletResponse) rs).setStatus(401);

        filter.doFilter(new MockHttpServletRequest("GET", "/api/kpis"), new MockHttpServletResponse(), chain);

        EndpointStats other = route(metrics.snapshot(), "GET", "outros");
        assertThat(other.requests()).isEqualTo(1);
        assertThat(metrics.snapshot().clientErrors()).isEqualTo(1);
    }

    @Test
    void ownEndpointIsNotCounted() throws Exception {
        filter.doFilter(new MockHttpServletRequest("GET", "/api/kpis/technical"), new MockHttpServletResponse(),
                (rq, rs) -> { });

        assertThat(metrics.snapshot().requests()).isZero();
    }

    /** SCRUM-1260: the OpenAPI description and the Swagger UI files are not API traffic. */
    @Test
    void apiDocumentationIsNotCounted() throws Exception {
        for (String path : new String[] {"/api/docs/openapi", "/api/docs/swagger-ui/index.html",
                "/api/docs/swagger-ui/swagger-ui-bundle.js"}) {
            filter.doFilter(new MockHttpServletRequest("GET", path), new MockHttpServletResponse(), (rq, rs) -> { });
        }

        assertThat(metrics.snapshot().requests()).isZero();
    }

    /** Only the /api/docs/ folder is left out, not a route that merely starts with the same letters. */
    @Test
    void pathThatOnlyStartsLikeTheDocsIsCounted() throws Exception {
        filter.doFilter(new MockHttpServletRequest("GET", "/api/docsearch"), new MockHttpServletResponse(),
                (rq, rs) -> ((MockHttpServletResponse) rs).setStatus(404));

        assertThat(metrics.snapshot().requests()).isEqualTo(1);
    }

    @Test
    void exceptionCountsAsServerErrorAndPropagates() {
        FilterChain chain = (rq, rs) -> {
            throw new ServletException("boom");
        };

        assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest("POST", "/api/orders"),
                new MockHttpServletResponse(), chain)).isInstanceOf(ServletException.class);
        assertThat(metrics.snapshot().serverErrors()).isEqualTo(1);
    }
}
