package pt.ua.cantinago.orders;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import pt.ua.cantinago.catalog.CatalogService;
import pt.ua.cantinago.orders.domain.Order;

/**
 * US9.1, BR14: what a courier earned, per delivery, today and this month (Lisbon calendar), and how the
 * customers rated those deliveries (SCRUM-60).
 */
public record Earnings(List<Delivery> deliveries, BigDecimal today, BigDecimal thisMonth, BigDecimal total,
        BigDecimal averageRating, int ratings) {

    /** {@code stars} is null until the customer rates the delivery (SCRUM-60). */
    public record Delivery(long orderId, String vendorName, Instant deliveredAt, BigDecimal fee, BigDecimal tip,
            BigDecimal earning, Integer stars) {}

    public static Earnings of(List<Order> delivered, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, CatalogService.LISBON);
        YearMonth month = YearMonth.from(today);
        List<Delivery> list = delivered.stream()
                .map(o -> new Delivery(o.getId() == null ? 0 : o.getId(), o.getVendorName(), o.getDeliveredAt(),
                        o.getDeliveryFee(), o.getTip(), o.courierEarning(),
                        o.getRating() == null ? null : o.getRating().stars()))
                .toList();
        BigDecimal day = sum(list.stream().filter(d -> dayOf(d).equals(today)).toList());
        BigDecimal inMonth = sum(list.stream().filter(d -> YearMonth.from(dayOf(d)).equals(month)).toList());
        List<Integer> stars = list.stream().map(Delivery::stars).filter(Objects::nonNull).toList();
        BigDecimal average = stars.isEmpty() ? null : BigDecimal.valueOf(stars.stream().mapToInt(Integer::intValue).sum())
                .divide(BigDecimal.valueOf(stars.size()), 1, RoundingMode.HALF_UP);
        return new Earnings(list, day, inMonth, sum(list), average, stars.size());
    }

    private static LocalDate dayOf(Delivery d) {
        return LocalDate.ofInstant(d.deliveredAt(), CatalogService.LISBON);
    }

    private static BigDecimal sum(List<Delivery> list) {
        return list.stream().map(Delivery::earning).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }
}
