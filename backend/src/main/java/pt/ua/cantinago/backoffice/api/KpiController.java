package pt.ua.cantinago.backoffice.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.YearMonth;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.backoffice.CourierCoverage;
import pt.ua.cantinago.backoffice.CourierCoverageService;
import pt.ua.cantinago.backoffice.KpiService;
import pt.ua.cantinago.backoffice.Kpis;

/** US11.1 and US11.3: the service manager's indicators for a month ({@code ?month=2026-12}). */
@Tag(name = "Indicadores",
        description = "Indicadores do serviço e cobertura de estafetas, para a gestora do serviço "
                + "(US5.3, US11.1, US11.3)")
@RestController
@RequestMapping("/api/kpis")
public class KpiController {

    private final KpiService kpis;
    private final CourierCoverageService coverage;

    public KpiController(KpiService kpis, CourierCoverageService coverage) {
        this.kpis = kpis;
        this.coverage = coverage;
    }

    /** US5.3: couriers expected per weekday and hour, from their free time; hours below the minimum are short. */
    @Operation(summary = "Estafetas previstos por hora (US5.3)",
            description = "Por dia da semana e hora, a partir do horário livre; as horas abaixo do mínimo vêm "
                + "assinaladas.")
    @GetMapping("/couriers-per-hour")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public CourierCoverage couriersPerHour() {
        return coverage.current();
    }

    @Operation(summary = "Indicadores do mês (US11.1, US11.3)",
            description = "Do mês indicado (month, AAAA-MM), ou do atual se for omitido.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "Pedido inválido ou mês no futuro")
    @GetMapping
    @PreAuthorize("hasRole('MANAGER')")
    public Kpis kpis(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return kpis.kpis(month);
    }
}
