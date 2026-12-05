package pt.ua.cantinago.telemetry;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import pt.ua.cantinago.backoffice.metrics.TelemetryStats;

/** US11.4, SLO2: delay between a reading and its arrival, under 5 s. */
class TelemetryLagRecorderTest {

    private static final Instant NOW = Instant.parse("2026-12-05T11:00:00Z");

    private final TelemetryLagRecorder recorder = new TelemetryLagRecorder(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void noReadingsNoStats() {
        TelemetryStats stats = recorder.telemetryStats();

        assertThat(stats.readings()).isZero();
        assertThat(stats.p95Ms()).isNull();
        assertThat(stats.meanMs()).isNull();
        assertThat(stats.maxMs()).isNull();
        assertThat(stats.withinSlo()).isNull();
        assertThat(stats.lastReadingAt()).isNull();
        assertThat(stats.sloMs()).isEqualTo(5000);
    }

    @Test
    void delayIsReceivedMinusRead() {
        recorder.record(NOW.minusSeconds(2));

        TelemetryStats stats = recorder.telemetryStats();
        assertThat(stats.readings()).isEqualTo(1);
        assertThat(stats.maxMs()).isEqualTo(2000.0);
        assertThat(stats.withinSlo()).isEqualTo(1.0);
        assertThat(stats.lastReadingAt()).isEqualTo(NOW);
    }

    @Test
    void fiveSecondsIsWithinSlo() {
        recorder.record(NOW.minusSeconds(5));

        assertThat(recorder.telemetryStats().withinSlo()).isEqualTo(1.0);
    }

    @Test
    void overFiveSecondsIsNot() {
        recorder.record(NOW.minus(Duration.ofSeconds(5).plusMillis(1)));

        assertThat(recorder.telemetryStats().withinSlo()).isEqualTo(0.0);
    }

    @Test
    void readingFromTheFutureCountsAsNoDelay() {
        recorder.record(NOW.plusSeconds(3));

        assertThat(recorder.telemetryStats().maxMs()).isEqualTo(0.0);
        assertThat(recorder.telemetryStats().meanMs()).isEqualTo(0.0);
    }
}
