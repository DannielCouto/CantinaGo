package pt.ua.cantinago.backoffice.metrics;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;

/** US11.4: the technical metrics since the backend started (in memory, lost on restart). */
@Service
public class TechnicalMetricsService {

    private final ApiMetrics api;
    private final TelemetryLagSource telemetry;
    private final Clock clock;
    private final Instant since;

    public TechnicalMetricsService(ApiMetrics api, TelemetryLagSource telemetry, Clock clock) {
        this.api = api;
        this.telemetry = telemetry;
        this.clock = clock;
        this.since = clock.instant();
    }

    public TechnicalMetrics metrics() {
        return new TechnicalMetrics(since, clock.instant(), api.snapshot(), telemetry.telemetryStats());
    }
}
