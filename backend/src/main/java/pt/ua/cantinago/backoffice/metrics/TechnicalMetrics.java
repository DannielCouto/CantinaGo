package pt.ua.cantinago.backoffice.metrics;

import java.time.Instant;

/** US11.4: the platform's health, counted from {@code since} (the backend start) to {@code at}. */
public record TechnicalMetrics(Instant since, Instant at, ApiStats api, TelemetryStats telemetry) {}
