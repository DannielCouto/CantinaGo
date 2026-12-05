package pt.ua.cantinago.backoffice.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** US11.4: the histogram behind the latency and telemetry delay figures, at its bucket bounds. */
class LatencyHistogramTest {

    private final LatencyHistogram histogram = new LatencyHistogram();

    private void record(int times, Duration d) {
        for (int i = 0; i < times; i++) {
            histogram.record(d);
        }
    }

    @Test
    void emptyHasNoStats() {
        assertThat(histogram.count()).isZero();
        assertThat(histogram.meanMs()).isNull();
        assertThat(histogram.p95Ms()).isNull();
        assertThat(histogram.maxMs()).isNull();
        assertThat(histogram.share(300)).isNull();
    }

    @Test
    void exactlyOnTheBoundIsInside() {
        histogram.record(Duration.ofMillis(300));

        assertThat(histogram.share(300)).isEqualTo(1.0);
    }

    @Test
    void justAboveTheBoundIsOutside() {
        histogram.record(Duration.ofMillis(300).plusNanos(1));

        assertThat(histogram.share(300)).isEqualTo(0.0);
        assertThat(histogram.share(400)).isEqualTo(1.0);
    }

    @Test
    void p95WithNineteenOfTwentyFast() {
        record(19, Duration.ofMillis(10));
        record(1, Duration.ofMillis(900));

        assertThat(histogram.p95Ms()).isEqualTo(10L);
    }

    @Test
    void p95WithEighteenOfTwentyFast() {
        record(18, Duration.ofMillis(10));
        record(2, Duration.ofMillis(900));

        assertThat(histogram.p95Ms()).isEqualTo(1000L);
    }

    @Test
    void p95InTheOverflowIsTheMaxRoundedUp() {
        histogram.record(Duration.ofNanos(12_345_200_000L));

        assertThat(histogram.p95Ms()).isEqualTo(12_346L);
        assertThat(histogram.maxMs()).isEqualTo(12_345.2);
    }

    @Test
    void meanAndMax() {
        histogram.record(Duration.ofMillis(10));
        histogram.record(Duration.ofMillis(30));

        assertThat(histogram.meanMs()).isEqualTo(20.0);
        assertThat(histogram.maxMs()).isEqualTo(30.0);
    }

    @Test
    void negativeCountsAsZero() {
        histogram.record(Duration.ofSeconds(-5));

        assertThat(histogram.count()).isEqualTo(1);
        assertThat(histogram.maxMs()).isEqualTo(0.0);
        assertThat(histogram.share(1)).isEqualTo(1.0);
    }

    @Test
    void shareNeedsABound() {
        assertThatThrownBy(() -> histogram.share(301)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void recordsFromManyThreads() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> done = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                done.add(pool.submit(() -> record(10_000, Duration.ofMillis(5))));
            }
            for (Future<?> f : done) {
                f.get();
            }
        } finally {
            pool.shutdown();
        }

        assertThat(histogram.count()).isEqualTo(80_000);
        assertThat(histogram.share(5)).isEqualTo(1.0);
    }
}
