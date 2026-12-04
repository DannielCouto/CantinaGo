package pt.ua.cantinago.backoffice.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import pt.ua.cantinago.backoffice.UsageRules;

/** The single row of usage rules (id 1). */
@Entity
@Table(name = "usage_rules")
public class UsageRulesEntity {

    public static final long ID = 1L;

    @Id
    private Long id;

    private int maxRentalMinutes;
    private int minBattery;
    private int reservationMinutes;
    private BigDecimal deposit;
    private int overtimeBlockMinutes;
    private BigDecimal overtimeBlockPrice;
    private boolean safetyTrainingRequired;
    private int slaNormalHours;
    private int slaCriticalHours;

    protected UsageRulesEntity() {
        // JPA
    }

    public UsageRules toRules() {
        return new UsageRules(maxRentalMinutes, minBattery, reservationMinutes, deposit, overtimeBlockMinutes,
                overtimeBlockPrice, safetyTrainingRequired, slaNormalHours, slaCriticalHours);
    }

    public void apply(UsageRules rules) {
        this.maxRentalMinutes = rules.maxRentalMinutes();
        this.minBattery = rules.minBattery();
        this.reservationMinutes = rules.reservationMinutes();
        this.deposit = rules.deposit();
        this.overtimeBlockMinutes = rules.overtimeBlockMinutes();
        this.overtimeBlockPrice = rules.overtimeBlockPrice();
        this.safetyTrainingRequired = rules.safetyTrainingRequired();
        this.slaNormalHours = rules.slaNormalHours();
        this.slaCriticalHours = rules.slaCriticalHours();
    }
}
