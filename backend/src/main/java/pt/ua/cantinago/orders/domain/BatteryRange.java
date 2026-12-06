package pt.ua.cantinago.orders.domain;

import java.math.BigDecimal;

/**
 * BR18: an order is only offered when the e-bike's battery covers the trip (bike → point of sale →
 * delivery address) with a margin: {@code trip × (100 + margin) / 100 ≤ battery × kmPerPercent}.
 */
public final class BatteryRange {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private BatteryRange() {}

    public static boolean canComplete(int batteryPercent, double tripKm, BigDecimal kmPerPercent, int marginPercent) {
        if (tripKm < 0) {
            throw new IllegalArgumentException("tripKm must not be negative");
        }
        BigDecimal needed = BigDecimal.valueOf(tripKm).multiply(HUNDRED.add(BigDecimal.valueOf(marginPercent)));
        BigDecimal range = kmPerPercent.multiply(BigDecimal.valueOf(batteryPercent)).multiply(HUNDRED);
        return needed.compareTo(range) <= 0;
    }
}
