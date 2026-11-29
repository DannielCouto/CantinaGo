package pt.ua.cantinago.orders;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import pt.ua.cantinago.catalog.CatalogService;
import pt.ua.cantinago.orders.domain.Order;

/** US9.1, BR14: what a courier earned, per delivery, today and this month (Lisbon calendar). */
public record Earnings(List<Delivery> deliveries, BigDecimal today, BigDecimal thisMonth, BigDecimal total) {

    public record Delivery(long orderId, String vendorName, Instant deliveredAt, BigDecimal fee, BigDecimal tip,
            BigDecimal earning) {}

    public static Earnings of(List<Order> delivered, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, CatalogService.LISBON);
        YearMonth month = YearMonth.from(today);
        List<Delivery> list = delivered.stream()
                .map(o -> new Delivery(o.getId() == null ? 0 : o.getId(), o.getVendorName(), o.getDeliveredAt(),
                        o.getDeliveryFee(), o.getTip(), o.courierEarning()))
                .toList();
        BigDecimal day = sum(list.stream().filter(d -> dayOf(d).equals(today)).toList());
        BigDecimal inMonth = sum(list.stream().filter(d -> YearMonth.from(dayOf(d)).equals(month)).toList());
        return new Earnings(list, day, inMonth, sum(list));
    }

    private static LocalDate dayOf(Delivery d) {
        return LocalDate.ofInstant(d.deliveredAt(), CatalogService.LISBON);
    }

    private static BigDecimal sum(List<Delivery> list) {
        return list.stream().map(Delivery::earning).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }
}
