package pt.ua.cantinago.backoffice.metrics;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * US11.4: durations in fixed buckets, counted since it was created. The bounds include the SLO
 * targets (300, 500, 800 ms and 5 s), so the share within a target is exact; the p95 is the bound
 * of its bucket, an upper limit. Thread-safe.
 */
public final class LatencyHistogram {

    static final long[] BOUNDS_MS = {
        1, 2, 5, 10, 25, 50, 100, 150, 200, 250, 300, 400, 500, 600, 800, 1000, 1500, 2000, 3000, 5000, 10000
    };

    private static final double NANOS_PER_MS = 1_000_000.0;

    /** One per bound, plus the overflow bucket at the end. */
    private final LongAdder[] buckets = new LongAdder[BOUNDS_MS.length + 1];
    private final LongAdder count = new LongAdder();
    private final LongAdder totalNanos = new LongAdder();
    private final AtomicLong maxNanos = new AtomicLong();

    public LatencyHistogram() {
        for (int i = 0; i < buckets.length; i++) {
            buckets[i] = new LongAdder();
        }
    }

    /** Records a duration; a negative one (clocks out of step) counts as zero. */
    public void record(Duration d) {
        long nanos = Math.max(0, d.toNanos());
        buckets[bucketOf(nanos)].increment();
        count.increment();
        totalNanos.add(nanos);
        maxNanos.accumulateAndGet(nanos, Math::max);
    }

    public long count() {
        return count.sum();
    }

    public Double meanMs() {
        long n = count();
        return n == 0 ? null : totalNanos.sum() / NANOS_PER_MS / n;
    }

    public Double maxMs() {
        return count() == 0 ? null : maxNanos.get() / NANOS_PER_MS;
    }

    /** The bound of the first bucket holding 95 % of the durations; in the overflow, the max rounded up. */
    public Long p95Ms() {
        long n = count();
        if (n == 0) {
            return null;
        }
        long needed = (long) Math.ceil(0.95 * n);
        long seen = 0;
        for (int i = 0; i < BOUNDS_MS.length; i++) {
            seen += buckets[i].sum();
            if (seen >= needed) {
                return BOUNDS_MS[i];
            }
        }
        return (long) Math.ceil(maxMs());
    }

    /** The fraction of durations at or under {@code limitMs}, which must be one of the bounds. */
    public Double share(long limitMs) {
        int last = indexOfBound(limitMs);
        long n = count();
        if (n == 0) {
            return null;
        }
        long within = 0;
        for (int i = 0; i <= last; i++) {
            within += buckets[i].sum();
        }
        return (double) within / n;
    }

    private static int bucketOf(long nanos) {
        for (int i = 0; i < BOUNDS_MS.length; i++) {
            if (nanos <= BOUNDS_MS[i] * 1_000_000L) {
                return i;
            }
        }
        return BOUNDS_MS.length;
    }

    private static int indexOfBound(long limitMs) {
        for (int i = 0; i < BOUNDS_MS.length; i++) {
            if (BOUNDS_MS[i] == limitMs) {
                return i;
            }
        }
        throw new IllegalArgumentException(limitMs + " ms is not a bucket bound");
    }
}
