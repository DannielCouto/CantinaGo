package pt.ua.cantinago.rentals.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * BR5, written test-first: 0.50 EUR per 15-minute block started above the maximum duration.
 * Durations count in whole seconds, so sub-second differences (e.g. timestamp precision in the
 * database) never start a block.
 */
class OvertimeTest {

    private static final BigDecimal BLOCK_PRICE = new BigDecimal("0.50");

    @ParameterizedTest(name = "{0} with max {1} min -> {2} EUR")
    @CsvSource({
        "PT0M,      120, 0.00",
        "PT119M,    120, 0.00",
        "PT120M,    120, 0.00",
        "PT120M0.999S, 120, 0.00",
        "PT120M1S,  120, 0.50",
        "PT121M,    120, 0.50",
        "PT135M,    120, 0.50",
        "PT136M,    120, 1.00",
        "PT140M,    120, 1.00",
        "PT150M,    120, 1.00",
        "PT151M,    120, 1.50",
        "PT150M,    150, 0.00",
        "PT151M,    150, 0.50"
    })
    void br5ChargesEachStartedBlock(Duration used, int maxMinutes, String expected) {
        assertThat(Overtime.charge(used, maxMinutes, 15, BLOCK_PRICE)).isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "block of {0} min: 130 min -> {1} EUR")
    @CsvSource({"10, 0.50", "5, 1.00"})
    void blockLengthIsConfigurable(int blockMinutes, String expected) {
        assertThat(Overtime.charge(Duration.ofMinutes(130), 120, blockMinutes, BLOCK_PRICE))
                .isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "result has scale 2")
    @CsvSource({"PT136M"})
    void resultIsInCents(Duration used) {
        assertThat(Overtime.charge(used, 120, 15, BLOCK_PRICE).scale()).isEqualTo(2);
    }
}
