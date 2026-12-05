package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.catalog.CatalogService;
import pt.ua.cantinago.catalog.domain.Vendor;
import pt.ua.cantinago.orders.domain.GeoPoint;

/** SCRUM-49: where the points of sale are. */
class CatalogVendorPositionsTest {

    private final CatalogService catalog = mock(CatalogService.class);

    private static Vendor vendor(long id, Double lat, Double lon) {
        Vendor v = new Vendor("V" + id, List.of(), Set.of());
        ReflectionTestUtils.setField(v, "id", id);
        ReflectionTestUtils.setField(v, "latitude", lat);
        ReflectionTestUtils.setField(v, "longitude", lon);
        return v;
    }

    @Test
    void vendorsWithoutCoordinatesAreLeftOut() {
        when(catalog.vendors()).thenReturn(List.of(vendor(1L, 40.6237, -8.6575), vendor(2L, null, null)));

        assertThat(new CatalogVendorPositions(catalog).all()).containsExactly(
                java.util.Map.entry(1L, new GeoPoint(40.6237, -8.6575)));
    }
}
