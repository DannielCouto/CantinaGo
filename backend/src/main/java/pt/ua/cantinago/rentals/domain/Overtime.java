package pt.ua.cantinago.rentals.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;

/** BR5: overtime charged per block started above the rental's maximum duration. */
public final class Overtime {

    private Overtime() {}

    public static BigDecimal charge(Duration used, int maxMinutes, int blockMinutes, BigDecimal blockPrice) {
        // Whole seconds: sub-second noise (e.g. database timestamp precision) never starts a block.
        long overSeconds = used.toSeconds() - Duration.ofMinutes(maxMinutes).toSeconds();
        if (overSeconds <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        long blockSeconds = Duration.ofMinutes(blockMinutes).toSeconds();
        long blocks = (overSeconds + blockSeconds - 1) / blockSeconds; // ceiling: a started block counts
        return blockPrice.multiply(BigDecimal.valueOf(blocks)).setScale(2, RoundingMode.HALF_UP);
    }
}
