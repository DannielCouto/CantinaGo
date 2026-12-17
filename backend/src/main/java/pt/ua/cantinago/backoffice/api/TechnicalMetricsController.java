package pt.ua.cantinago.backoffice.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.backoffice.metrics.TechnicalMetrics;
import pt.ua.cantinago.backoffice.metrics.TechnicalMetricsService;

/** US11.4: API latency, error rate and telemetry delay, for the service manager and the admin. */
@Tag(name = "Indicadores técnicos",
        description = "Latência e taxa de erro da API e atraso da telemetria (US11.4)")
@RestController
@RequestMapping("/api/kpis/technical")
public class TechnicalMetricsController {

    private final TechnicalMetricsService service;

    public TechnicalMetricsController(TechnicalMetricsService service) {
        this.service = service;
    }

    @Operation(summary = "Métricas técnicas (US11.4)",
            description = "Desde o arranque: pedidos, erros e percentis de latência por rota, com os SLO, e o "
                + "atraso da telemetria.")
    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public TechnicalMetrics metrics() {
        return service.metrics();
    }
}
