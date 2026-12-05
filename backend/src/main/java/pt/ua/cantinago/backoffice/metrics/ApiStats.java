package pt.ua.cantinago.backoffice.metrics;

import java.util.List;

/**
 * US11.4: the API requests since the backend started. {@code errorRate} counts server errors (5xx);
 * client errors (4xx) are counted apart. Rates, mean and p95 are null without requests.
 */
public record ApiStats(
        long requests,
        long serverErrors,
        Double errorRate,
        long clientErrors,
        Long p95Ms,
        Double meanMs,
        Double maxMs,
        List<EndpointStats> endpoints) {}
