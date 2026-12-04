package pt.ua.cantinago.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pt.ua.cantinago.backoffice.OrderRules;

/** BR10, BR13 and BR15, written test-first with the boundary values of Product Specs 3.2. */
class OrderRulesCalcTest {

    private static final OrderRules RULES = OrderRules.defaults();

    /** BR13: campus (building and room) 1.50 EUR; an address in the surrounding zone 2.50 EUR. */
    @Test
    void br13FeeDependsOnTheZone() {
        assertThat(DeliveryFee.of(DeliveryLocation.campus(4L, "Edifício 4 — DETI", "4.2.15", 40.6333, -8.6595), RULES))
                .isEqualByComparingTo("1.50");
        assertThat(DeliveryFee.of(DeliveryLocation.address("Rua X", 40.6400, -8.6450), RULES))
                .isEqualByComparingTo("2.50");
    }

    /** BR10: an address within 2 km of the campus centre: 2.0 km accepted, 2.1 km refused. */
    @ParameterizedTest(name = "{0} km -> inside={1}")
    @CsvSource({"0.0, true", "1.5, true", "2.0, true", "2.1, false", "5.0, false"})
    void br10ServiceZoneRadius(double km, boolean inside) {
        double[] point = Geo.pointAtDistanceNorth(RULES.campusLatitude(), RULES.campusLongitude(), km);

        assertThat(ServiceZone.contains(RULES, point[0], point[1])).isEqualTo(inside);
    }

    @Test
    void distanceBetweenTwoKnownPointsOnCampus() {
        // DETI to Cantina do Crasto: about 1 km
        assertThat(Geo.distanceKm(40.63331, -8.65954, 40.62420, -8.65667)).isBetween(0.9, 1.1);
    }

    /**
     * BR15: at least 30 minutes ahead and at most until the end of the next working day.
     * 2026-11-24 is a Tuesday; 2026-11-27 a Friday.
     */
    @ParameterizedTest(name = "now {0}, deliver {1} -> {2}")
    @CsvSource({
        "2026-11-24T11:00, 2026-11-24T11:29, false",
        "2026-11-24T11:00, 2026-11-24T11:30, true",
        "2026-11-24T11:00, 2026-11-24T10:59, false",
        "2026-11-24T11:00, 2026-11-25T12:00, true",
        "2026-11-24T11:00, 2026-11-25T23:59, true",
        "2026-11-24T11:00, 2026-11-26T00:00, false",
        "2026-11-24T11:00, 2026-11-26T12:00, false",
        "2026-11-27T11:00, 2026-11-30T12:00, true",
        "2026-11-27T11:00, 2026-12-01T12:00, false"
    })
    void br15LeadTime(LocalDateTime now, LocalDateTime deliverAt, boolean accepted) {
        assertThat(LeadTime.accepts(now, deliverAt, RULES)).isEqualTo(accepted);
    }

    @Test
    void defaultsMatchTheSpecs() {
        assertThat(RULES.serviceRadiusKm()).isEqualByComparingTo(new BigDecimal("2.0"));
        assertThat(RULES.minLeadMinutes()).isEqualTo(30);
    }
}
