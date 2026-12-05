package pt.ua.cantinago.telemetry;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;
import pt.ua.cantinago.backoffice.metrics.LatencyHistogram;
import pt.ua.cantinago.backoffice.metrics.TelemetryLagSource;
import pt.ua.cantinago.backoffice.metrics.TelemetryStats;

/** US11.4, SLO2: how long readings take to arrive, since the backend started, in memory. */
@Component
public class TelemetryLagRecorder implements TelemetryLagSource {

    /** SLO2: the state is updated less than 5 s after the reading. */
    static final long SLO_MS = 5000;

    private final Clock clock;
    private final LatencyHistogram delays = new LatencyHistogram();
    private final AtomicReference<Instant> lastReadingAt = new AtomicReference<>();

    public TelemetryLagRecorder(Clock clock) {
        this.clock = clock;
    }

    /** A reading taken at {@code readAt} has just arrived; a reading from the future counts as no delay. */
    public void record(Instant readAt) {
        Instant now = clock.instant();
        delays.record(Duration.between(readAt, now));
        lastReadingAt.set(now);
    }

    @Override
    public TelemetryStats telemetryStats() {
        return new TelemetryStats(delays.count(), delays.p95Ms(), delays.meanMs(), delays.maxMs(), SLO_MS,
                delays.share(SLO_MS), lastReadingAt.get());
    }
}
