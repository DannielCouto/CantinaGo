package pt.ua.cantinago.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * US2.3, BR16: the staff choose when they take orders, within the service hours. A delivery time must
 * fall in the ordering hours; both ends included.
 */
class OrderHoursTest {

    private static ServiceWindow w(String opens, String closes) {
        return new ServiceWindow(LocalTime.parse(opens), LocalTime.parse(closes));
    }

    private static Vendor canteen() {
        return new Vendor("Cantina do Crasto", List.of(w("11:30", "14:30"), w("19:00", "21:00")), Set.of(9L));
    }

    @Test
    void byDefaultOrdersAreTakenForTheWholeService() {
        Vendor v = canteen();

        assertThat(v.getOrderWindows()).containsExactly(w("11:30", "14:30"), w("19:00", "21:00"));
    }

    // 2026-11-24 is a Tuesday.
    @ParameterizedTest(name = "{0} -> takes orders={1}")
    @CsvSource({
        "2026-11-24T11:59, false",
        "2026-11-24T12:00, true",
        "2026-11-24T13:30, true",
        "2026-11-24T13:31, false",
        "2026-11-24T14:30, false",
        "2026-11-24T19:30, false"
    })
    void deliveriesOnlyWithinTheOrderingHours(LocalDateTime at, boolean takes) {
        Vendor v = canteen();
        v.setOrderWindows(List.of(w("12:00", "13:30")));

        assertThat(v.orderHours().isOpenAt(at)).isEqualTo(takes);
        assertThat(v.hours().isOpenAt(at)).as("the service hours do not change")
                .isEqualTo(at.getHour() < 15 || at.getHour() >= 19);
    }

    /** The ordering hours may take the whole service window, ends included. */
    @Test
    void theWholeServiceWindowIsAllowed() {
        Vendor v = canteen();

        v.setOrderWindows(List.of(w("11:30", "14:30"), w("19:00", "21:00")));

        assertThat(v.getOrderWindows()).hasSize(2);
    }

    @ParameterizedTest(name = "{0}–{1} is outside the service")
    @CsvSource({"11:29, 12:00", "14:00, 14:31", "14:00, 19:30", "10:00, 11:00"})
    void notOutsideTheServiceHours(String opens, String closes) {
        Vendor v = canteen();

        assertThatThrownBy(() -> v.setOrderWindows(List.of(w(opens, closes))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(v.getOrderWindows()).hasSize(2);
    }

    @Test
    void windowsDoNotOverlap() {
        Vendor v = canteen();

        assertThatThrownBy(() -> v.setOrderWindows(List.of(w("12:00", "13:00"), w("13:00", "14:00"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void windowsAreKeptInOrder() {
        Vendor v = canteen();

        v.setOrderWindows(List.of(w("19:00", "20:00"), w("12:00", "13:00")));

        assertThat(v.getOrderWindows()).containsExactly(w("12:00", "13:00"), w("19:00", "20:00"));
    }

    /** No windows: the point of sale takes no orders, but still serves. */
    @Test
    void noWindowsMeansNoOrders() {
        Vendor v = canteen();

        v.setOrderWindows(List.of());

        assertThat(v.orderHours().isOpenAt(LocalDateTime.parse("2026-11-24T12:00"))).isFalse();
        assertThat(v.hours().isOpenAt(LocalDateTime.parse("2026-11-24T12:00"))).isTrue();
    }
}
