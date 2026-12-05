package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import pt.ua.cantinago.backoffice.DeliveryStats;
import pt.ua.cantinago.orders.domain.DeliveryTimes;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;

/** US11.1: deliveries, the time from ready to delivered, and the cancellation figures. */
class OrderDeliveryStatsTest {

    private static final Instant FROM = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-20T18:00:00Z");
    private static final Instant NOON = Instant.parse("2026-12-03T12:00:00Z");

    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderDeliveryStats stats = new OrderDeliveryStats(orders);

    private static DeliveryTimes delivered(Instant readyAt, Instant deliveredAt) {
        return new DeliveryTimes(readyAt, deliveredAt);
    }

    private void deliveredInPeriod(DeliveryTimes... delivered) {
        when(orders.findDeliveryTimes(FROM, TO)).thenReturn(List.of(delivered));
    }

    @Test
    void averageIsFromReadyToDelivered() {
        deliveredInPeriod(delivered(NOON, NOON.plusSeconds(600)), delivered(NOON, NOON.plusSeconds(1200)));

        DeliveryStats s = stats.deliveryStats(FROM, TO);

        assertThat(s.deliveries()).isEqualTo(2);
        assertThat(s.averageDeliveryMinutes()).isEqualTo(15.0);
    }

    @Test
    void deliveryWithoutReadyTimeIsCountedButNotAveraged() {
        deliveredInPeriod(delivered(null, NOON), delivered(NOON, NOON.plusSeconds(720)));

        DeliveryStats s = stats.deliveryStats(FROM, TO);

        assertThat(s.deliveries()).isEqualTo(2);
        assertThat(s.averageDeliveryMinutes()).isEqualTo(12.0);
    }

    @Test
    void noDeliveriesMeansNullAverage() {
        deliveredInPeriod();

        DeliveryStats s = stats.deliveryStats(FROM, TO);

        assertThat(s.deliveries()).isZero();
        assertThat(s.averageDeliveryMinutes()).isNull();
    }

    @Test
    void cancellationsAreCountedOverOrdersCreatedInThePeriod() {
        deliveredInPeriod();
        when(orders.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(FROM, TO)).thenReturn(4L);
        when(orders.countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(OrderStatus.CANCELLED, FROM, TO))
                .thenReturn(1L);

        DeliveryStats s = stats.deliveryStats(FROM, TO);

        assertThat(s.ordersCreated()).isEqualTo(4);
        assertThat(s.cancelled()).isEqualTo(1);
    }
}
