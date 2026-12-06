package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

/** SCRUM-48 (US6.2): orders for the same destination, due about the same time, go in one trip. */
class TripGroupTest {

    private static final double LAT = 40.63331;
    private static final double LON = -8.65954;
    private static final Instant AT = Instant.parse("2026-11-24T13:00:00Z");

    private static Order to(double metresNorth, Instant deliverAt) {
        double[] p = Geo.pointAtDistanceNorth(LAT, LON, metresNorth / 1000);
        return new Order(7L, 2L, "Cantina do Crasto",
                List.of(new OrderLine(20L, "Sopa", new BigDecimal("1.00"), 1)),
                DeliveryLocation.address("Rua de Teste", p[0], p[1]), deliverAt, AT, new BigDecimal("1.50"), "1111",
                "token");
    }

    @ParameterizedTest(name = "{0} m apart → same trip {1}")
    @CsvSource({"0, true", "200, true", "201, false"})
    void sameDestinationIsWithin200Metres(int metres, boolean same) {
        assertThat(TripGroup.sameTrip(to(0, AT), to(metres, AT))).isEqualTo(same);
    }

    @ParameterizedTest(name = "{0} s apart → same trip {1}")
    @CsvSource({"900, true", "901, false", "-900, true", "-901, false"})
    void deliveryTimesWithin15Minutes(long seconds, boolean same) {
        assertThat(TripGroup.sameTrip(to(0, AT), to(0, AT.plusSeconds(seconds)))).isEqualTo(same);
    }

    @Test
    void aCampusRoomInTheSameBuildingIsTheSameDestination() {
        Order room1 = new Order(7L, 2L, "Cantina do Crasto",
                List.of(new OrderLine(20L, "Sopa", new BigDecimal("1.00"), 1)),
                DeliveryLocation.campus(4L, "Edifício 4 — DETI", "4.2.15", LAT, LON), AT, AT, new BigDecimal("1.50"),
                "1111", "token");
        Order room2 = new Order(8L, 3L, "Cantina de Santiago",
                List.of(new OrderLine(30L, "Prato", new BigDecimal("3.00"), 1)),
                DeliveryLocation.campus(4L, "Edifício 4 — DETI", "4.1.08", LAT, LON), AT.plus(Duration.ofMinutes(10)),
                AT, new BigDecimal("1.50"), "2222", "token2");

        assertThat(TripGroup.sameTrip(room1, room2)).isTrue();
    }
}
