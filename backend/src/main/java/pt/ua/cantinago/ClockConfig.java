package pt.ua.cantinago;

import java.time.Clock;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * A single clock bean so time-based rules (BR6, BR9, BR15) can be tested with a fixed clock. It
 * ticks in microseconds, the precision PostgreSQL stores, so instants read back equal those written.
 */
@Configuration
public class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }
}
