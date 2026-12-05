package pt.ua.cantinago.backoffice.metrics;

/** US11.4: the telemetry delay, provided by the telemetry module (it depends on backoffice, not the reverse). */
public interface TelemetryLagSource {

    TelemetryStats telemetryStats();
}
