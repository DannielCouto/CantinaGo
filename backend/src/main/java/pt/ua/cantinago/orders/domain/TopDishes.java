package pt.ua.cantinago.orders.domain;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** SCRUM-64 (US11.2): the most ordered dishes, by number of dishes, to plan production. */
public final class TopDishes {

    /** {@code quantity}: dishes ordered; {@code orders}: orders that had it. */
    public record DishCount(long productId, String name, int quantity, int orders) {

        DishCount plus(int moreQuantity) {
            return new DishCount(productId, name, quantity + moreQuantity, orders + 1);
        }
    }

    private TopDishes() {}

    /** The {@code limit} dishes ordered most; ties go to the dish in more orders, then by name. */
    public static List<DishCount> of(List<Order> orders, int limit) {
        Map<Long, DishCount> byProduct = new LinkedHashMap<>();
        for (Order o : orders) {
            for (OrderLine l : o.getLines()) {
                byProduct.merge(l.productId(), new DishCount(l.productId(), l.productName(), l.quantity(), 1),
                        (a, b) -> a.plus(b.quantity()));
            }
        }
        return byProduct.values().stream()
                .sorted(Comparator.comparingInt(DishCount::quantity).reversed()
                        .thenComparing(Comparator.comparingInt(DishCount::orders).reversed())
                        .thenComparing(DishCount::name))
                .limit(limit)
                .toList();
    }
}
