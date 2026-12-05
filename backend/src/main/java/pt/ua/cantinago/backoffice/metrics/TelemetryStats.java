package pt.ua.cantinago.backoffice.metrics;

import java.time.Instant;

/**
 * US11.4, SLO2: delay between a telemetry reading and its arrival, since the backend started.
 * Mean, p95, max, share within the target and last reading are null without readings.
 */
public record TelemetryStats(
        long readings, Long p95Ms, Double meanMs, Double maxMs, long sloMs, Double withinSlo, Instant lastReadingAt) {}
