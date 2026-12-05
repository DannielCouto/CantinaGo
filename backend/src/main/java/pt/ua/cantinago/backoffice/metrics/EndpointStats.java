package pt.ua.cantinago.backoffice.metrics;

/**
 * US11.4: the requests to one route ({@code path} is the Spring route, e.g.
 * {@code /api/stations/{id}/ebikes}, or "outros"). {@code sloMs} and {@code withinSlo} only for the
 * routes with an SLO (Product Specs 4.2).
 */
public record EndpointStats(
        String method,
        String path,
        long requests,
        long serverErrors,
        Double errorRate,
        Long p95Ms,
        Double meanMs,
        Double maxMs,
        Long sloMs,
        Double withinSlo) {}
