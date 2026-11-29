package pt.ua.cantinago.acceptance;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/** A clock the scenarios can move forward ("passam 15 minutos"). Starts at the real time. */
public class TestClock extends Clock {

    private volatile Instant now = realNow();

    public void advance(Duration d) {
        now = now.plus(d);
    }

    public void setTo(Instant instant) {
        now = instant;
    }

    public void reset() {
        now = realNow();
    }

    /** Microseconds, like the production clock and PostgreSQL. */
    private static Instant realNow() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return now;
    }
}
