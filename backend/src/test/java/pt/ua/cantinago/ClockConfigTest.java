package pt.ua.cantinago;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import org.junit.jupiter.api.RepeatedTest;

class ClockConfigTest {

    /**
     * PostgreSQL keeps microseconds and rounds the rest, so an instant with nanoseconds would come
     * back different from the database (and a 2-hour repair would read as 119 minutes).
     */
    @RepeatedTest(20)
    void instantsHaveMicrosecondPrecision() {
        Clock clock = new ClockConfig().clock();

        assertThat(clock.instant().getNano() % 1_000).isZero();
    }
}
