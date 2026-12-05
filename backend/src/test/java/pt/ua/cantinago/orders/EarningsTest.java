package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderStatus;

/** US9.1, BR14: earnings per delivery, per day and per month (Lisbon calendar). */
class EarningsTest {

    private static Order delivered(String at, String fee) {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        ReflectionTestUtils.setField(o, "deliveredAt", Instant.parse(at));
        ReflectionTestUtils.setField(o, "deliveryFee", new BigDecimal(fee));
        ReflectionTestUtils.setField(o, "courierId", 6L);
        return o;
    }

    @Test
    void sumsTodayThisMonthAndAll() {
        Instant now = Instant.parse("2026-11-24T15:00:00Z");
        List<Order> done = List.of(
                delivered("2026-11-24T12:00:00Z", "1.50"),
                delivered("2026-11-24T13:00:00Z", "2.50"),
                delivered("2026-11-03T12:00:00Z", "1.50"),
                delivered("2026-10-30T12:00:00Z", "1.50"));

        Earnings e = Earnings.of(done, now);

        assertThat(e.today()).isEqualByComparingTo("4.00");
        assertThat(e.thisMonth()).isEqualByComparingTo("5.50");
        assertThat(e.total()).isEqualByComparingTo("7.00");
        assertThat(e.deliveries()).hasSize(4);
    }

    /** Lisbon calendar: 23:30 UTC on 31 May is already 1 June in Lisbon (UTC+1). */
    @Test
    void daysFollowLisbonTime() {
        Earnings e = Earnings.of(List.of(delivered("2026-05-31T23:30:00Z", "1.50")),
                Instant.parse("2026-06-01T10:00:00Z"));

        assertThat(e.today()).isEqualByComparingTo("1.50");
        assertThat(e.thisMonth()).isEqualByComparingTo("1.50");
    }

    /** SCRUM-60: the average of the rated deliveries, to one decimal; null with none rated. */
    @Test
    void averageOfTheRatedDeliveries() {
        Instant now = Instant.parse("2026-11-24T15:00:00Z");
        Order five = delivered("2026-11-24T12:00:00Z", "1.50");
        five.rate(5, "", now);
        Order four = delivered("2026-11-24T13:00:00Z", "1.50");
        four.rate(4, "", now);
        Order unrated = delivered("2026-11-24T14:00:00Z", "1.50");

        Earnings e = Earnings.of(List.of(five, four, unrated), now);

        assertThat(e.averageRating()).isEqualByComparingTo("4.5");
        assertThat(e.ratings()).isEqualTo(2);
        assertThat(e.deliveries()).extracting(Earnings.Delivery::stars).containsExactly(5, 4, null);
    }

    @Test
    void noAverageWithoutRatings() {
        Earnings e = Earnings.of(List.of(delivered("2026-11-24T12:00:00Z", "1.50")), Instant.parse("2026-11-24T15:00:00Z"));

        assertThat(e.averageRating()).isNull();
        assertThat(e.ratings()).isZero();
    }

    /** Rounded half up: 4, 4 and 5 average 4.33…, shown as 4.3. */
    @Test
    void averageToOneDecimal() {
        Instant now = Instant.parse("2026-11-24T15:00:00Z");
        List<Order> done = List.of(delivered("2026-11-24T10:00:00Z", "1.50"), delivered("2026-11-24T11:00:00Z", "1.50"),
                delivered("2026-11-24T12:00:00Z", "1.50"));
        done.get(0).rate(4, "", now);
        done.get(1).rate(4, "", now);
        done.get(2).rate(5, "", now);

        assertThat(Earnings.of(done, now).averageRating()).isEqualByComparingTo("4.3");
    }
}
