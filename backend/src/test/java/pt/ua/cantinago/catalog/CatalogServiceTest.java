package pt.ua.cantinago.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.catalog.domain.Product;
import pt.ua.cantinago.catalog.domain.ProductRepository;
import pt.ua.cantinago.catalog.domain.ServiceWindow;
import pt.ua.cantinago.catalog.domain.Vendor;
import pt.ua.cantinago.catalog.domain.VendorRepository;

class CatalogServiceTest {

    private static final long FERNANDA = 9L;

    private final VendorRepository vendors = mock(VendorRepository.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private Vendor crasto;
    private Product peixe;

    @BeforeEach
    void setUp() {
        crasto = new Vendor("Cantina do Crasto", List.of(new ServiceWindow(LocalTime.of(11, 30), LocalTime.of(14, 30))),
                Set.of(FERNANDA));
        ReflectionTestUtils.setField(crasto, "id", 2L);
        peixe = new Product(2L, "Peixe grelhado", "Com legumes", new BigDecimal("3.10"));
        ReflectionTestUtils.setField(peixe, "id", 20L);
        when(vendors.findById(2L)).thenReturn(Optional.of(crasto));
        when(products.findById(20L)).thenReturn(Optional.of(peixe));
    }

    private CatalogService at(String instant) {
        return new CatalogService(vendors, products, Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }

    /** BR16 in Lisbon time: 12:00 UTC on a winter Tuesday is 12:00 in Lisbon. */
    @Test
    void openNowFollowsTheServiceHoursInLisbon() {
        assertThat(at("2026-11-24T12:00:00Z").isOpenNow(crasto)).isTrue();
        assertThat(at("2026-11-24T15:00:00Z").isOpenNow(crasto)).isFalse();
    }

    /** In summer Lisbon is UTC+1: 13:45 UTC is 14:45 local, after the lunch window. */
    @Test
    void openNowUsesSummerTime() {
        assertThat(at("2026-06-16T13:45:00Z").isOpenNow(crasto)).isFalse();
        assertThat(at("2026-06-16T13:15:00Z").isOpenNow(crasto)).isTrue();
    }

    /** US2.1: the menu of a point of sale. */
    @Test
    void menuListsTheProducts() {
        when(products.findByVendorIdOrderByName(2L)).thenReturn(List.of(peixe));

        assertThat(at("2026-11-24T12:00:00Z").menu(2L)).containsExactly(peixe);
    }

    @Test
    void menuOfAnUnknownVendorIs404() {
        when(vendors.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> at("2026-11-24T12:00:00Z").menu(99L)).isInstanceOf(VendorNotFoundException.class);
    }

    /** US2.2: staff of the point of sale marks a dish as sold out. */
    @Test
    void staffMarksADishSoldOut() {
        Product p = at("2026-11-24T12:00:00Z").setSoldOut(FERNANDA, 2L, 20L, true);

        assertThat(p.isSoldOut()).isTrue();
    }

    @Test
    void listsTheSoldOutProductsOfAPointOfSale() {
        Product sopa = new Product(2L, "Sopa do dia", "", new BigDecimal("0.80"));
        ReflectionTestUtils.setField(sopa, "id", 21L);
        peixe.setSoldOut(true);
        when(products.findByVendorIdOrderByName(2L)).thenReturn(List.of(peixe, sopa));

        assertThat(at("2026-11-24T12:00:00Z").soldOutProducts(2L)).containsExactly(20L);
    }

    @Test
    void staffOfAnotherPointOfSaleCannot() {
        assertThatThrownBy(() -> at("2026-11-24T12:00:00Z").setSoldOut(10L, 2L, 20L, true))
                .isInstanceOf(NotStaffOfVendorException.class);
        assertThat(peixe.isSoldOut()).isFalse();
    }

    @Test
    void aProductOfAnotherVendorIsNotFound() {
        Product other = new Product(3L, "Tosta", "", new BigDecimal("1.80"));
        when(products.findById(30L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> at("2026-11-24T12:00:00Z").setSoldOut(FERNANDA, 2L, 30L, true))
                .isInstanceOf(ProductNotFoundException.class);
    }
}
