package pt.ua.cantinago.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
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
    private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 24);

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

        assertThat(at("2026-11-24T12:00:00Z").menu(2L, TUESDAY)).containsExactly(peixe);
    }

    /** US2.1: the menu of the day has only the dishes served on that weekday. */
    @Test
    void menuChangesWithTheDay() {
        Product francesinha = new Product(2L, "Francesinha", "", new BigDecimal("4.50"),
                Set.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY));
        when(products.findByVendorIdOrderByName(2L)).thenReturn(List.of(francesinha, peixe));
        CatalogService catalog = at("2026-11-24T12:00:00Z");

        assertThat(catalog.menu(2L, TUESDAY)).containsExactly(francesinha, peixe);
        assertThat(catalog.menu(2L, TUESDAY.plusDays(1))).containsExactly(peixe);
    }

    /** The day is the current one in Lisbon, also when UTC is still on the day before. */
    @Test
    void menuWithoutADateIsTodaysInLisbon() {
        Product francesinha = new Product(2L, "Francesinha", "", new BigDecimal("4.50"), Set.of(DayOfWeek.TUESDAY));
        when(products.findByVendorIdOrderByName(2L)).thenReturn(List.of(francesinha));

        assertThat(at("2026-06-15T23:30:00Z").menu(2L, null)).containsExactly(francesinha);
    }

    @Test
    void noMenuOnceTheServiceOfTheDayIsOver() {
        when(products.findByVendorIdOrderByName(2L)).thenReturn(List.of(peixe));

        assertThat(at("2026-11-24T14:31:00Z").menu(2L, TUESDAY)).isEmpty();
    }

    @Test
    void menuOfAnUnknownVendorIs404() {
        when(vendors.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> at("2026-11-24T12:00:00Z").menu(99L, TUESDAY)).isInstanceOf(VendorNotFoundException.class);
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

    /** US2.3: the staff of the point of sale set its ordering hours. */
    @Test
    void staffSetTheOrderingHours() {
        Vendor v = at("2026-11-24T10:00:00Z").setOrderWindows(FERNANDA, 2L,
                List.of(new ServiceWindow(LocalTime.of(12, 0), LocalTime.of(13, 30))));

        assertThat(v.getOrderWindows()).containsExactly(new ServiceWindow(LocalTime.of(12, 0), LocalTime.of(13, 30)));
    }

    @Test
    void onlyItsStaffSetTheOrderingHours() {
        assertThatThrownBy(() -> at("2026-11-24T10:00:00Z").setOrderWindows(8L, 2L, List.of()))
                .isInstanceOf(NotStaffOfVendorException.class);
        assertThat(crasto.getOrderWindows()).hasSize(1);
    }

    /** US2.3: past the ordering hours of the day there is no menu left to order from. */
    @Test
    void noMenuOnceTheOrderingHoursAreOver() {
        when(products.findByVendorIdOrderByName(2L)).thenReturn(List.of(peixe));
        crasto.setOrderWindows(List.of(new ServiceWindow(LocalTime.of(11, 30), LocalTime.of(12, 0))));

        assertThat(at("2026-11-24T12:01:00Z").menu(2L, TUESDAY)).isEmpty();
        assertThat(at("2026-11-24T12:00:00Z").menu(2L, TUESDAY)).containsExactly(peixe);
    }
}
