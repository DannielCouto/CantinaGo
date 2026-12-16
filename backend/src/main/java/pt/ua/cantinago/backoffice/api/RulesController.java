package pt.ua.cantinago.backoffice.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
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
import pt.ua.cantinago.backoffice.OrderRules;
import pt.ua.cantinago.backoffice.OrderRulesService;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;

/** US7.14: usage rules. Anyone logged in reads them; only the service manager changes them. */
@Tag(name = "Regras",
        description = "Regras de utilização das e-bikes e de entrega, que só a gestora do serviço altera "
                + "(US7.14, SCRUM-53)")
@RestController
@RequestMapping("/api/rules")
public class RulesController {

    private final UsageRulesService rules;
    private final OrderRulesService orderRules;

    public RulesController(UsageRulesService rules, OrderRulesService orderRules) {
        this.rules = rules;
        this.orderRules = orderRules;
    }

    public record OrderRulesRequest(
            @NotNull @DecimalMin("0.1") BigDecimal serviceRadiusKm,
            @DecimalMin("-90") @DecimalMax("90") double campusLatitude,
            @DecimalMin("-180") @DecimalMax("180") double campusLongitude,
            @NotNull @DecimalMin("0.00") BigDecimal campusFee,
            @NotNull @DecimalMin("0.00") BigDecimal addressFee,
            @Min(0) int minLeadMinutes,
            @Min(1) int maxOrdersNormalBike,
            @Min(1) int maxOrdersCargoBike,
            @Min(1) int acceptSeconds,
            @NotNull @DecimalMin("0.01") @DecimalMax("999.99") @Digits(integer = 3, fraction = 2)
                    BigDecimal kmPerBatteryPercent,
            @Min(0) int rangeMarginPercent,
            @Min(0) int minCouriersPerHour) {

        OrderRules toRules() {
            return new OrderRules(serviceRadiusKm, campusLatitude, campusLongitude, campusFee, addressFee,
                    minLeadMinutes, maxOrdersNormalBike, maxOrdersCargoBike, acceptSeconds, kmPerBatteryPercent,
                    rangeMarginPercent, minCouriersPerHour);
        }
    }

    /** Delivery rules (zone, fees, lead time, simultaneous orders, time to accept, battery range). */
    @Operation(summary = "Regras de entrega",
            description = "Zona de serviço, taxas, antecedência, pedidos em simultâneo, tempo para aceitar e "
                + "autonomia.")
    @GetMapping("/orders")
    public OrderRules getOrderRules() {
        return orderRules.current();
    }

    @Operation(summary = "Alterar regras de entrega")
    @PutMapping("/orders")
    @PreAuthorize("hasRole('MANAGER')")
    public OrderRules updateOrderRules(@Valid @RequestBody OrderRulesRequest req) {
        return orderRules.update(req.toRules());
    }

    /** SCRUM-53: the service area drawn on the map, from 500 m to 10 km, to the 100 m. */
    public record ServiceAreaRequest(
            @NotNull @DecimalMin("0.5") @DecimalMax("10.0") @Digits(integer = 2, fraction = 1) BigDecimal radiusKm,
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}

    @Operation(summary = "Definir a zona de serviço (SCRUM-53)",
            description = "Centro e raio, de 500 m a 10 km, em passos de 100 m.")
    @PutMapping("/orders/service-area")
    @PreAuthorize("hasRole('MANAGER')")
    public OrderRules setServiceArea(@Valid @RequestBody ServiceAreaRequest req) {
        return orderRules.setServiceArea(req.radiusKm(), req.latitude(), req.longitude());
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

    @Operation(summary = "Regras de utilização (US7.14)",
            description = "Duração máxima, bateria mínima, reserva, caução, tempo extra, formação e prazos de "
                + "manutenção.")
    @GetMapping
    public UsageRules get() {
        return rules.current();
    }

    @Operation(summary = "Alterar regras de utilização (US7.14)")
    @PutMapping
    @PreAuthorize("hasRole('MANAGER')")
    public UsageRules update(@Valid @RequestBody RulesRequest req) {
        return rules.update(req.toRules());
    }
}
