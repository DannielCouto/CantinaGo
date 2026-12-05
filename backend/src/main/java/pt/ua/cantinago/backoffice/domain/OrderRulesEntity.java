package pt.ua.cantinago.backoffice.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import pt.ua.cantinago.backoffice.OrderRules;

/** The single row of delivery rules (id 1). */
@Entity
@Table(name = "order_rules")
public class OrderRulesEntity {

    public static final long ID = 1L;

    @Id
    private Long id;

    private BigDecimal serviceRadiusKm;
    private double campusLatitude;
    private double campusLongitude;
    private BigDecimal campusFee;
    private BigDecimal addressFee;
    private int minLeadMinutes;
    private int maxOrdersNormalBike;
    private int maxOrdersCargoBike;
    private int acceptSeconds;
    private BigDecimal kmPerBatteryPercent;
    private int rangeMarginPercent;
    private int minCouriersPerHour;

    protected OrderRulesEntity() {
        // JPA
    }

    public OrderRules toRules() {
        return new OrderRules(serviceRadiusKm, campusLatitude, campusLongitude, campusFee, addressFee, minLeadMinutes,
                maxOrdersNormalBike, maxOrdersCargoBike, acceptSeconds, kmPerBatteryPercent, rangeMarginPercent,
                minCouriersPerHour);
    }

    public void apply(OrderRules r) {
        serviceRadiusKm = r.serviceRadiusKm();
        campusLatitude = r.campusLatitude();
        campusLongitude = r.campusLongitude();
        campusFee = r.campusFee();
        addressFee = r.addressFee();
        minLeadMinutes = r.minLeadMinutes();
        maxOrdersNormalBike = r.maxOrdersNormalBike();
        maxOrdersCargoBike = r.maxOrdersCargoBike();
        acceptSeconds = r.acceptSeconds();
        kmPerBatteryPercent = r.kmPerBatteryPercent();
        rangeMarginPercent = r.rangeMarginPercent();
        minCouriersPerHour = r.minCouriersPerHour();
    }
}
