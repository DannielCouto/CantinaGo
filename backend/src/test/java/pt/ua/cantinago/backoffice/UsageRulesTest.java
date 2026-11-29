package pt.ua.cantinago.backoffice;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class UsageRulesTest {

    @ParameterizedTest(name = "min battery {0} -> valid={1}")
    @CsvSource({"-1, false", "0, true", "20, true", "100, true", "101, false"})
    void minBatteryIsAPercentage(int minBattery, boolean valid) {
        check(valid, () -> rules(120, minBattery, 15, "10.00", 15, "0.50"));
    }

    @ParameterizedTest(name = "max duration {0} -> valid={1}")
    @CsvSource({"0, false", "1, true", "120, true"})
    void maxDurationIsPositive(int minutes, boolean valid) {
        check(valid, () -> rules(minutes, 20, 15, "10.00", 15, "0.50"));
    }

    @ParameterizedTest(name = "reservation window {0} -> valid={1}")
    @CsvSource({"0, false", "1, true"})
    void reservationWindowIsPositive(int minutes, boolean valid) {
        check(valid, () -> rules(120, 20, minutes, "10.00", 15, "0.50"));
    }

    @ParameterizedTest(name = "overtime block {0} -> valid={1}")
    @CsvSource({"0, false", "1, true"})
    void overtimeBlockIsPositive(int minutes, boolean valid) {
        check(valid, () -> rules(120, 20, 15, "10.00", minutes, "0.50"));
    }

    @ParameterizedTest(name = "deposit {0} / block price {1} -> valid={2}")
    @CsvSource({"-0.01, 0.50, false", "0.00, 0.50, true", "10.00, -0.01, false", "10.00, 0.00, true"})
    void amountsAreNotNegative(String deposit, String blockPrice, boolean valid) {
        check(valid, () -> rules(120, 20, 15, deposit, 15, blockPrice));
    }

    @ParameterizedTest(name = "SLA normal {0} h / critical {1} h -> valid={2}")
    @CsvSource({"24, 4, true", "1, 1, true", "0, 4, false", "24, 0, false"})
    void slaDeadlinesArePositive(int normalHours, int criticalHours, boolean valid) {
        check(valid, () -> new UsageRules(120, 20, 15, BigDecimal.TEN, 15, BigDecimal.ONE, true, normalHours,
                criticalHours));
    }

    private static UsageRules rules(int maxMinutes, int minBattery, int reservationMinutes, String deposit,
            int blockMinutes, String blockPrice) {
        return new UsageRules(maxMinutes, minBattery, reservationMinutes, new BigDecimal(deposit), blockMinutes,
                new BigDecimal(blockPrice), true, 24, 4);
    }

    private static void check(boolean valid, Runnable build) {
        if (valid) {
            assertThatCode(build::run).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(build::run).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
