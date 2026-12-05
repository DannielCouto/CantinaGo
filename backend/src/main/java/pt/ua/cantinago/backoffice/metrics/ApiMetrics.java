package pt.ua.cantinago.backoffice.metrics;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import org.springframework.stereotype.Component;

/**
 * US11.4: API requests since the backend started, per method and Spring route, in memory. The routes
 * with an SLO (Product Specs 4.2) are always listed first; then the busiest others, at most 10.
 */
@Component
public class ApiMetrics {

    static final String OTHER = "outros";
    static final int OTHER_ROUTES_SHOWN = 10;
    /** Entries besides "outros" (one per method). Requests arrive before authentication: keep it bounded. */
    static final int MAX_ROUTES = 200;
    static final String OTHER_METHOD = "OTHER";

    private static final Set<String> METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS");

    /** SLO1, SLO3 and SLO4: p95 targets in ms, in the order they are listed. */
    private static final Map<String, Long> SLO_MS = sloTargets();

    private final Map<String, Route> routes = new ConcurrentHashMap<>();
    private final Counts total = new Counts();

    private static Map<String, Long> sloTargets() {
        Map<String, Long> targets = new LinkedHashMap<>();
        targets.put("POST /api/reservations", 500L);
        targets.put("POST /api/orders", 800L);
        targets.put("GET /api/stations/{id}/ebikes", 300L);
        return targets;
    }

    /**
     * One request; {@code route} is null when Spring matched none (refused by security). A route outside
     * {@code /api/} (Spring's static resource fallback "/**" for unknown paths) also counts as "outros";
     * unknown methods count as "OTHER"; once {@link #MAX_ROUTES} entries exist, new ones go to "outros".
     */
    public void record(String method, String route, int status, Duration duration) {
        String m = METHODS.contains(method) ? method : OTHER_METHOD;
        String path = route != null && route.startsWith("/api/") ? route : OTHER;
        if (routes.size() >= MAX_ROUTES && !routes.containsKey(m + " " + path)) {
            path = OTHER;
        }
        String p = path;
        routes.computeIfAbsent(m + " " + p, k -> new Route(m, p)).counts.add(status, duration);
        total.add(status, duration);
    }

    /** The number of distinct method + route entries kept. */
    int routeCount() {
        return routes.size();
    }

    public ApiStats snapshot() {
        List<EndpointStats> endpoints = new ArrayList<>();
        SLO_MS.forEach((key, slo) -> {
            Route r = routes.get(key);
            String[] parts = key.split(" ", 2);
            endpoints.add((r != null ? r.counts : new Counts()).toEndpoint(parts[0], parts[1], slo));
        });
        routes.entrySet().stream()
                .filter(e -> !SLO_MS.containsKey(e.getKey()))
                .map(Map.Entry::getValue)
                .sorted(Comparator.comparingLong((Route r) -> r.counts.histogram.count()).reversed()
                        .thenComparing(r -> r.method + " " + r.path))
                .limit(OTHER_ROUTES_SHOWN)
                .forEach(r -> endpoints.add(r.counts.toEndpoint(r.method, r.path, null)));
        long requests = total.histogram.count();
        return new ApiStats(requests, total.serverErrors.sum(), total.errorRate(), total.clientErrors.sum(),
                total.histogram.p95Ms(), total.histogram.meanMs(), total.histogram.maxMs(), endpoints);
    }

    private record Route(String method, String path, Counts counts) {
        Route(String method, String path) {
            this(method, path, new Counts());
        }
    }

    private static final class Counts {
        private final LatencyHistogram histogram = new LatencyHistogram();
        private final LongAdder serverErrors = new LongAdder();
        private final LongAdder clientErrors = new LongAdder();

        void add(int status, Duration duration) {
            histogram.record(duration);
            if (status >= 500) {
                serverErrors.increment();
            } else if (status >= 400) {
                clientErrors.increment();
            }
        }

        Double errorRate() {
            long n = histogram.count();
            return n == 0 ? null : (double) serverErrors.sum() / n;
        }

        EndpointStats toEndpoint(String method, String path, Long sloMs) {
            return new EndpointStats(method, path, histogram.count(), serverErrors.sum(), errorRate(),
                    histogram.p95Ms(), histogram.meanMs(), histogram.maxMs(), sloMs,
                    sloMs == null ? null : histogram.share(sloMs));
        }
    }
}
