package pt.ua.cantinago.backoffice.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** US11.4: API requests counted per route, with the SLO routes of Product Specs 4.2 first. */
class ApiMetricsTest {

    private static final Duration MS3 = Duration.ofMillis(3);

    private final ApiMetrics metrics = new ApiMetrics();

    private static EndpointStats route(ApiStats stats, String method, String path) {
        return stats.endpoints().stream()
                .filter(e -> e.method().equals(method) && e.path().equals(path))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void sloRoutesAreAlwaysListedFirstEvenWithoutRequests() {
        List<EndpointStats> endpoints = metrics.snapshot().endpoints();

        assertThat(endpoints).extracting(e -> e.method() + " " + e.path() + " " + e.sloMs()).containsExactly(
                "POST /api/reservations 500", "POST /api/orders 800", "GET /api/stations/{id}/ebikes 300");
        assertThat(endpoints).allSatisfy(e -> {
            assertThat(e.requests()).isZero();
            assertThat(e.errorRate()).isNull();
            assertThat(e.p95Ms()).isNull();
            assertThat(e.withinSlo()).isNull();
        });
    }

    @Test
    void serverAndClientErrorsAreCountedApart() {
        for (int status : new int[] {200, 404, 409, 500, 503}) {
            metrics.record("GET", "/api/vendors", status, MS3);
        }

        ApiStats stats = metrics.snapshot();
        EndpointStats vendors = route(stats, "GET", "/api/vendors");

        assertThat(vendors.requests()).isEqualTo(5);
        assertThat(vendors.serverErrors()).isEqualTo(2);
        assertThat(vendors.errorRate()).isEqualTo(0.4);
        assertThat(stats.serverErrors()).isEqualTo(2);
        assertThat(stats.clientErrors()).isEqualTo(2);
        assertThat(stats.errorRate()).isEqualTo(0.4);
    }

    @Test
    void requestWithoutRouteCountsAsOutros() {
        metrics.record("GET", null, 401, MS3);

        assertThat(route(metrics.snapshot(), "GET", "outros").requests()).isEqualTo(1);
    }

    @Test
    void withinSloOnlyOnSloRoutes() {
        metrics.record("POST", "/api/orders", 201, Duration.ofMillis(800));
        metrics.record("POST", "/api/orders", 201, Duration.ofMillis(801));
        metrics.record("GET", "/api/vendors", 200, MS3);

        ApiStats stats = metrics.snapshot();
        EndpointStats orders = route(stats, "POST", "/api/orders");
        EndpointStats vendors = route(stats, "GET", "/api/vendors");

        assertThat(orders.sloMs()).isEqualTo(800L);
        assertThat(orders.withinSlo()).isEqualTo(0.5);
        assertThat(vendors.sloMs()).isNull();
        assertThat(vendors.withinSlo()).isNull();
    }

    @Test
    void otherRoutesByRequestsAtMostTen() {
        for (int r = 1; r <= 12; r++) {
            for (int i = 0; i < r; i++) {
                metrics.record("GET", "/api/route" + r, 200, MS3);
            }
        }

        List<EndpointStats> endpoints = metrics.snapshot().endpoints();

        assertThat(endpoints).hasSize(13);
        assertThat(endpoints.get(3).path()).isEqualTo("/api/route12");
        assertThat(endpoints.get(12).path()).isEqualTo("/api/route3");
        assertThat(endpoints).extracting(EndpointStats::path).doesNotContain("/api/route1", "/api/route2");
    }

    @Test
    void totalsAddUpAllRoutes() {
        metrics.record("GET", "/api/vendors", 200, Duration.ofMillis(10));
        metrics.record("GET", "/api/vendors", 200, Duration.ofMillis(20));
        metrics.record("POST", "/api/orders", 201, Duration.ofMillis(30));

        ApiStats stats = metrics.snapshot();

        assertThat(stats.requests()).isEqualTo(3);
        assertThat(stats.meanMs()).isEqualTo(20.0);
        assertThat(stats.maxMs()).isEqualTo(30.0);
        assertThat(stats.p95Ms()).isEqualTo(50L);
        assertThat(stats.errorRate()).isEqualTo(0.0);
    }

    /** Any client can send any method token, before authentication: unknown ones share one entry. */
    @Test
    void unknownMethodsShareOneEntry() {
        for (int i = 0; i < 1000; i++) {
            metrics.record("FOO" + i, "/api/vendors", 400, MS3);
        }

        assertThat(metrics.routeCount()).isEqualTo(1);
        assertThat(route(metrics.snapshot(), "OTHER", "/api/vendors").requests()).isEqualTo(1000);
    }

    /** Spring's static resource fallback reports "/**" for unknown paths: that is not an API route. */
    @Test
    void routeOutsideTheApiCountsAsOutros() {
        metrics.record("GET", "/**", 404, MS3);

        assertThat(route(metrics.snapshot(), "GET", "outros").requests()).isEqualTo(1);
    }

    @Test
    void routesAreCappedAndTheRestCountAsOutros() {
        for (int i = 0; i < ApiMetrics.MAX_ROUTES + 50; i++) {
            metrics.record("GET", "/api/route" + i, 200, MS3);
        }

        // The cap, plus the one "outros" entry the overflow goes to.
        assertThat(metrics.routeCount()).isEqualTo(ApiMetrics.MAX_ROUTES + 1);
        assertThat(metrics.snapshot().requests()).isEqualTo(ApiMetrics.MAX_ROUTES + 50);
        assertThat(route(metrics.snapshot(), "GET", "outros").requests()).isEqualTo(50);
    }
}
