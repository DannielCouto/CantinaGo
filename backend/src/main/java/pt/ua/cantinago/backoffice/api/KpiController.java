package pt.ua.cantinago.backoffice.api;

import java.time.YearMonth;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.backoffice.KpiService;
import pt.ua.cantinago.backoffice.Kpis;

/** US11.1 and US11.3: the service manager's indicators for a month ({@code ?month=2026-12}). */
@RestController
@RequestMapping("/api/kpis")
public class KpiController {

    private final KpiService kpis;

    public KpiController(KpiService kpis) {
        this.kpis = kpis;
    }

    @GetMapping
    @PreAuthorize("hasRole('MANAGER')")
    public Kpis kpis(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return kpis.kpis(month);
    }
}
