package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

/** SCRUM-39 (US3.6): the courier is arriving when their e-bike was seen near the delivery point just now. */
class ArrivalTest {

    private static final Instant NOW = Instant.parse("2026-11-24T13:00:00Z");
    private static final GeoPoint DOOR = new GeoPoint(40.63331, -8.65954);

    private static GeoPoint north(double km) {
        double[] p = Geo.pointAtDistanceNorth(DOOR.latitude(), DOOR.longitude(), km);
        return new GeoPoint(p[0], p[1]);
    }

    @ParameterizedTest
    @CsvSource({"0.000, true", "0.300, true", "0.301, false", "1.000, false"})
    void within300Metres(double km, boolean arriving) {
        assertThat(Arrival.isArriving(north(km), NOW, DOOR, NOW)).isEqualTo(arriving);
    }

    @ParameterizedTest
    @CsvSource({"0, true", "120, true", "121, false"})
    void seenInTheLastTwoMinutes(long secondsAgo, boolean arriving) {
        assertThat(Arrival.isArriving(north(0.1), NOW.minus(Duration.ofSeconds(secondsAgo)), DOOR, NOW))
                .isEqualTo(arriving);
    }

    @Test
    void anUnknownPositionIsNotArriving() {
        assertThat(Arrival.isArriving(null, NOW, DOOR, NOW)).isFalse();
        assertThat(Arrival.isArriving(north(0.1), null, DOOR, NOW)).isFalse();
    }
}
