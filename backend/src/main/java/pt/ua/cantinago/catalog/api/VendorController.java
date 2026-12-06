package pt.ua.cantinago.catalog.api;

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

    @GetMapping
    public List<VendorDto> vendors() {
        return catalog.vendors().stream().map(v -> VendorDto.from(v, catalog.isOpenNow(v))).toList();
    }

    @GetMapping("/{id}/products")
    public List<ProductDto> menu(@PathVariable long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return catalog.menu(id, date).stream().map(ProductDto::from).toList();
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('STAFF')")
    public List<VendorDto> mine(@AuthenticationPrincipal Jwt jwt) {
        return catalog.vendorsOfStaff(Long.parseLong(jwt.getSubject())).stream()
                .map(v -> VendorDto.from(v, catalog.isOpenNow(v))).toList();
    }

    /** US2.3: replaces the ordering hours; an empty list stops taking orders. */
    @PutMapping("/{vendorId}/order-hours")
    @PreAuthorize("hasRole('STAFF')")
    public VendorDto orderHours(@AuthenticationPrincipal Jwt jwt, @PathVariable long vendorId,
            @Valid @RequestBody OrderHoursRequest req) {
        List<ServiceWindow> windows = req.windows().stream()
                .map(w -> new ServiceWindow(w.opensAt(), w.closesAt())).toList();
        Vendor v = catalog.setOrderWindows(Long.parseLong(jwt.getSubject()), vendorId, windows);
        return VendorDto.from(v, catalog.isOpenNow(v));
    }

    @PutMapping("/{vendorId}/products/{productId}/sold-out")
    @PreAuthorize("hasRole('STAFF')")
    public ProductDto soldOut(@AuthenticationPrincipal Jwt jwt, @PathVariable long vendorId,
            @PathVariable long productId, @Valid @RequestBody SoldOutRequest req) {
        return ProductDto.from(catalog.setSoldOut(Long.parseLong(jwt.getSubject()), vendorId, productId, req.soldOut()));
    }
}
