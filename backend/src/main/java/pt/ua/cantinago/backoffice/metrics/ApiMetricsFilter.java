package pt.ua.cantinago.backoffice.metrics;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

/**
 * US11.4: times every API request and counts it under the Spring route it matched. It runs before
 * Spring Security (see {@link ApiMetricsConfig}), so refused requests count too, under "outros".
 * The technical metrics endpoint itself is left out, so the panel's polling does not inflate them,
 * and so is the API documentation (SCRUM-1260): Swagger UI's scripts and styles are not API traffic.
 */
public class ApiMetricsFilter extends OncePerRequestFilter {

    static final String OWN_ENDPOINT = "/api/kpis/technical";
    static final String DOCS_PREFIX = "/api/docs/";

    private final ApiMetrics metrics;

    public ApiMetricsFilter(ApiMetrics metrics) {
        this.metrics = metrics;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals(OWN_ENDPOINT) || path.startsWith(DOCS_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.nanoTime();
        boolean failed = true;
        try {
            chain.doFilter(request, response);
            failed = false;
        } finally {
            Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            metrics.record(request.getMethod(), route instanceof String s ? s : null,
                    failed ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus(),
                    Duration.ofNanos(System.nanoTime() - start));
        }
    }
}
