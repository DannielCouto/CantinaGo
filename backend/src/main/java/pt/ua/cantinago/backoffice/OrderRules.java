package pt.ua.cantinago.backoffice;

import java.math.BigDecimal;

/**
 * Delivery rules set by the institutional client (Product Specs 3.2), next to the usage rules.
 *
 * @param serviceRadiusKm BR10 radius of the service zone around the campus centre
 * @param campusLatitude centre of the campus (BR10)
 * @param campusLongitude centre of the campus (BR10)
 * @param campusFee BR13 fee for a delivery to a building and room on campus (EUR)
 * @param addressFee BR13 fee for a delivery to an address in the surrounding zone (EUR)
 * @param minLeadMinutes BR15 minimum time between ordering and delivery
 * @param maxOrdersNormalBike BR8 simultaneous orders on a normal e-bike
 * @param maxOrdersCargoBike BR8 simultaneous orders on a cargo e-bike
 * @param acceptSeconds BR17 time a courier has to accept a proposed order
 */
public record OrderRules(
        BigDecimal serviceRadiusKm,
        double campusLatitude,
        double campusLongitude,
        BigDecimal campusFee,
        BigDecimal addressFee,
        int minLeadMinutes,
        int maxOrdersNormalBike,
        int maxOrdersCargoBike,
        int acceptSeconds) {

    public OrderRules {
        require(serviceRadiusKm != null && serviceRadiusKm.signum() > 0, "serviceRadiusKm must be positive");
        require(campusLatitude >= -90 && campusLatitude <= 90, "campusLatitude out of range");
        require(campusLongitude >= -180 && campusLongitude <= 180, "campusLongitude out of range");
        require(campusFee != null && campusFee.signum() >= 0, "campusFee must not be negative");
        require(addressFee != null && addressFee.signum() >= 0, "addressFee must not be negative");
        require(minLeadMinutes >= 0, "minLeadMinutes must not be negative");
        require(maxOrdersNormalBike > 0, "maxOrdersNormalBike must be positive");
        require(maxOrdersCargoBike > 0, "maxOrdersCargoBike must be positive");
        require(acceptSeconds > 0, "acceptSeconds must be positive");
    }

    /** The initial values of Product Specs 3.2; the campus centre is the Reitoria. */
    public static OrderRules defaults() {
        return new OrderRules(new BigDecimal("2.0"), 40.63128, -8.65744, new BigDecimal("1.50"),
                new BigDecimal("2.50"), 30, 2, 4, 60);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
