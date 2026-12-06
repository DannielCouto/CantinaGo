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
 * @param kmPerBatteryPercent BR18 kilometres an e-bike rides per % of battery
 * @param rangeMarginPercent BR18 safety margin added to the trip before comparing it with the range
 * @param minCouriersPerHour US5.3 fewer couriers expected than this in an hour is a shortage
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
        int acceptSeconds,
        BigDecimal kmPerBatteryPercent,
        int rangeMarginPercent,
        int minCouriersPerHour) {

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
        require(kmPerBatteryPercent != null && kmPerBatteryPercent.signum() > 0,
                "kmPerBatteryPercent must be positive");
        require(rangeMarginPercent >= 0, "rangeMarginPercent must not be negative");
        require(minCouriersPerHour >= 0, "minCouriersPerHour must not be negative");
    }

    /** SCRUM-53: the same rules with the service area (BR10) moved to another centre and radius. */
    public OrderRules withServiceArea(BigDecimal radiusKm, double latitude, double longitude) {
        return new OrderRules(radiusKm, latitude, longitude, campusFee, addressFee, minLeadMinutes,
                maxOrdersNormalBike, maxOrdersCargoBike, acceptSeconds, kmPerBatteryPercent, rangeMarginPercent,
                minCouriersPerHour);
    }

    /** The initial values of Product Specs 3.2; the campus centre is the Reitoria. */
    public static OrderRules defaults() {
        return new OrderRules(new BigDecimal("2.0"), 40.63128, -8.65744, new BigDecimal("1.50"),
                new BigDecimal("2.50"), 30, 2, 4, 60, new BigDecimal("0.50"), 20, 2);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
