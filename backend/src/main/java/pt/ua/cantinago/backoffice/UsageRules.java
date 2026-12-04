package pt.ua.cantinago.backoffice;

import java.math.BigDecimal;

/**
 * Usage rules set by the institutional client (US7.14; Product Specs, 3.2). Other modules read
 * them through {@link UsageRulesService#current()}.
 *
 * @param maxRentalMinutes BR2 maximum duration of a rental; a change only affects new rentals
 * @param minBattery BR1 minimum battery (%) to reserve or unlock an e-bike
 * @param reservationMinutes BR6 how long a reservation holds before it expires
 * @param deposit BR4 deposit charged when a rental starts (EUR)
 * @param overtimeBlockMinutes BR5 length of an overtime block
 * @param overtimeBlockPrice BR5 price of each started overtime block (EUR)
 * @param safetyTrainingRequired courier requirement checked on approval (US1.3)
 * @param slaNormalHours BR9 deadline of a normal maintenance ticket
 * @param slaCriticalHours BR9 deadline of a critical ticket (battery, brakes)
 */
public record UsageRules(
        int maxRentalMinutes,
        int minBattery,
        int reservationMinutes,
        BigDecimal deposit,
        int overtimeBlockMinutes,
        BigDecimal overtimeBlockPrice,
        boolean safetyTrainingRequired,
        int slaNormalHours,
        int slaCriticalHours) {

    public UsageRules {
        require(maxRentalMinutes > 0, "maxRentalMinutes must be positive");
        require(minBattery >= 0 && minBattery <= 100, "minBattery must be between 0 and 100");
        require(reservationMinutes > 0, "reservationMinutes must be positive");
        require(deposit != null && deposit.signum() >= 0, "deposit must not be negative");
        require(overtimeBlockMinutes > 0, "overtimeBlockMinutes must be positive");
        require(overtimeBlockPrice != null && overtimeBlockPrice.signum() >= 0,
                "overtimeBlockPrice must not be negative");
        require(slaNormalHours > 0, "slaNormalHours must be positive");
        require(slaCriticalHours > 0, "slaCriticalHours must be positive");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
