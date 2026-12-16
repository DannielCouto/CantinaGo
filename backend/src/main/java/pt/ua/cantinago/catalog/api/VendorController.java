package pt.ua.cantinago.catalog.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.catalog.CatalogService;
import pt.ua.cantinago.catalog.domain.ServiceWindow;
import pt.ua.cantinago.catalog.domain.Vendor;

/** US2.1: points of sale and menus (public); US2.2: staff marks products sold out. */
@Tag(name = "Catálogo",
        description = "Pontos de venda, ementas, horário de encomendas e pratos esgotados (US2.1, US2.2, US2.3)")
@RestController
@RequestMapping("/api/vendors")
public class VendorController {

    private final CatalogService catalog;

    public VendorController(CatalogService catalog) {
        this.catalog = catalog;
    }

    public record SoldOutRequest(@NotNull Boolean soldOut) {}

    public record WindowRequest(@NotNull LocalTime opensAt, @NotNull LocalTime closesAt) {}

    public record OrderHoursRequest(@NotNull @Size(max = 4) List<@Valid @NotNull WindowRequest> windows) {}

    @Operation(summary = "Listar pontos de venda (US2.1)",
            description = "Com a indicação de se aceitam encomendas agora.")
    @SecurityRequirements
    @GetMapping
    public List<VendorDto> vendors() {
        return catalog.vendors().stream().map(v -> VendorDto.from(v, catalog.isOpenNow(v))).toList();
    }

    @Operation(summary = "Ementa de um ponto de venda (US2.1)",
            description = "Os produtos do dia indicado (date, AAAA-MM-DD), ou de hoje se for omitido.")
    @SecurityRequirements
    @GetMapping("/{id}/products")
    public List<ProductDto> menu(@PathVariable long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return catalog.menu(id, date).stream().map(ProductDto::from).toList();
    }

    @Operation(summary = "Os meus pontos de venda",
            description = "Os pontos de venda onde o funcionário trabalha.")
    @GetMapping("/mine")
    @PreAuthorize("hasRole('STAFF')")
    public List<VendorDto> mine(@AuthenticationPrincipal Jwt jwt) {
        return catalog.vendorsOfStaff(Long.parseLong(jwt.getSubject())).stream()
                .map(v -> VendorDto.from(v, catalog.isOpenNow(v))).toList();
    }

    /** US2.3: replaces the ordering hours; an empty list stops taking orders. */
    @Operation(summary = "Definir o horário de encomendas (US2.3)",
            description = "Substitui as janelas (até 4). Uma lista vazia deixa de aceitar encomendas.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "403", description = "Papel sem acesso, ou não trabalha neste ponto de venda")
    @PutMapping("/{vendorId}/order-hours")
    @PreAuthorize("hasRole('STAFF')")
    public VendorDto orderHours(@AuthenticationPrincipal Jwt jwt, @PathVariable long vendorId,
            @Valid @RequestBody OrderHoursRequest req) {
        List<ServiceWindow> windows = req.windows().stream()
                .map(w -> new ServiceWindow(w.opensAt(), w.closesAt())).toList();
        Vendor v = catalog.setOrderWindows(Long.parseLong(jwt.getSubject()), vendorId, windows);
        return VendorDto.from(v, catalog.isOpenNow(v));
    }

    @Operation(summary = "Marcar produto como esgotado ou disponível (US2.2)")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "403", description = "Papel sem acesso, ou não trabalha neste ponto de venda")
    @PutMapping("/{vendorId}/products/{productId}/sold-out")
    @PreAuthorize("hasRole('STAFF')")
    public ProductDto soldOut(@AuthenticationPrincipal Jwt jwt, @PathVariable long vendorId,
            @PathVariable long productId, @Valid @RequestBody SoldOutRequest req) {
        return ProductDto.from(catalog.setSoldOut(Long.parseLong(jwt.getSubject()), vendorId, productId, req.soldOut()));
    }
}
