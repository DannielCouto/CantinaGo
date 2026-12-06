package pt.ua.cantinago.catalog;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.catalog.domain.Product;
import pt.ua.cantinago.catalog.domain.ProductRepository;
import pt.ua.cantinago.catalog.domain.ServiceWindow;
import pt.ua.cantinago.catalog.domain.Vendor;
import pt.ua.cantinago.catalog.domain.VendorRepository;

/** Points of sale and their menus (US2.1, US2.2). Service hours are in Lisbon time (BR16). */
@Service
public class CatalogService {

    public static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");

    private final VendorRepository vendors;
    private final ProductRepository products;
    private final Clock clock;

    public CatalogService(VendorRepository vendors, ProductRepository products, Clock clock) {
        this.vendors = vendors;
        this.products = products;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Vendor> vendors() {
        return vendors.findAllByOrderByName();
    }

    @Transactional(readOnly = true)
    public Vendor vendor(long id) {
        return vendors.findById(id).orElseThrow(() -> new VendorNotFoundException(id));
    }

    public boolean isOpenNow(Vendor vendor) {
        return vendor.hours().isOpenAt(LocalDateTime.ofInstant(clock.instant(), LISBON));
    }

    /**
     * US2.1: the menu of a day (today when null); sold-out products are listed as unavailable. Empty
     * when the point of sale does not serve that day, or no longer does. Before it opens there is
     * already a menu, since orders are placed ahead (BR15).
     */
    @Transactional(readOnly = true)
    public List<Product> menu(long vendorId, LocalDate date) {
        Vendor vendor = vendor(vendorId);
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), LISBON);
        LocalDate day = date == null ? now.toLocalDate() : date;
        if (!vendor.orderHours().stillServesOn(day, now)) {
            return List.of();
        }
        return products.findByVendorIdOrderByName(vendorId).stream().filter(p -> p.isServedOn(day)).toList();
    }

    @Transactional(readOnly = true)
    public Product product(long id) {
        return products.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }

    /** US2.3: only staff of the point of sale set when it takes orders. */
    @Transactional
    public Vendor setOrderWindows(long staffId, long vendorId, List<ServiceWindow> windows) {
        Vendor vendor = vendor(vendorId);
        if (!vendor.hasStaff(staffId)) {
            throw new NotStaffOfVendorException(vendorId);
        }
        vendor.setOrderWindows(windows);
        return vendor;
    }

    /** US2.2: only staff of the point of sale marks its products sold out (or back). */
    @Transactional
    public Product setSoldOut(long staffId, long vendorId, long productId, boolean soldOut) {
        if (!vendor(vendorId).hasStaff(staffId)) {
            throw new NotStaffOfVendorException(vendorId);
        }
        Product p = products.findById(productId)
                .filter(found -> found.getVendorId() == vendorId)
                .orElseThrow(() -> new ProductNotFoundException(productId));
        p.setSoldOut(soldOut);
        return p;
    }

    /** US2.2: ids of the products of a point of sale that are sold out. */
    @Transactional(readOnly = true)
    public Set<Long> soldOutProducts(long vendorId) {
        return products.findByVendorIdOrderByName(vendorId).stream()
                .filter(Product::isSoldOut)
                .map(Product::getId)
                .collect(Collectors.toSet());
    }

    /** The points of sale where a staff member works. */
    @Transactional(readOnly = true)
    public List<Vendor> vendorsOfStaff(long staffId) {
        return vendors.findAllByOrderByName().stream().filter(v -> v.hasStaff(staffId)).toList();
    }
}
