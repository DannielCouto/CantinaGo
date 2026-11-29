package pt.ua.cantinago.backoffice.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;

/** US7.14: usage rules. Anyone logged in reads them; only the service manager changes them. */
@RestController
@RequestMapping("/api/rules")
public class RulesController {

    private final UsageRulesService rules;

    public RulesController(UsageRulesService rules) {
        this.rules = rules;
    }

    public record RulesRequest(
            @Min(1) int maxRentalMinutes,
            @Min(0) @Max(100) int minBattery,
            @Min(1) int reservationMinutes,
            @NotNull @DecimalMin("0.00") BigDecimal deposit,
            @Min(1) int overtimeBlockMinutes,
            @NotNull @DecimalMin("0.00") BigDecimal overtimeBlockPrice,
            boolean safetyTrainingRequired,
            @Min(1) int slaNormalHours,
            @Min(1) int slaCriticalHours) {

        UsageRules toRules() {
            return new UsageRules(maxRentalMinutes, minBattery, reservationMinutes, deposit, overtimeBlockMinutes,
                    overtimeBlockPrice, safetyTrainingRequired, slaNormalHours, slaCriticalHours);
        }
    }

    @GetMapping
    public UsageRules get() {
        return rules.current();
    }

    @PutMapping
    @PreAuthorize("hasRole('MANAGER')")
    public UsageRules update(@Valid @RequestBody RulesRequest req) {
        return rules.update(req.toRules());
    }
}
