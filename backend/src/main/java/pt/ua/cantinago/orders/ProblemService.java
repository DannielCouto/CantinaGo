package pt.ua.cantinago.orders;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.Photo;
import pt.ua.cantinago.orders.domain.ProblemReport;
import pt.ua.cantinago.orders.domain.ProblemReport.Item;
import pt.ua.cantinago.orders.domain.ProblemReportRepository;
import pt.ua.cantinago.orders.domain.ProblemStatus;
import pt.ua.cantinago.payments.PaymentService;

/** SCRUM-61: customers report problems with delivered orders; the assistance refunds the dishes or not. */
@Service
public class ProblemService {

    static final int MAX_PHOTO_BYTES = 5 * 1024 * 1024;
    /** Pictures only: anything else could run in the operator's browser when the photo is opened. */
    private static final Set<String> PHOTO_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final OrderRepository orders;
    private final ProblemReportRepository problems;
    private final PaymentService payments;
    private final Clock clock;

    public ProblemService(OrderRepository orders, ProblemReportRepository problems, PaymentService payments,
            Clock clock) {
        this.orders = orders;
        this.problems = problems;
        this.payments = payments;
        this.clock = clock;
    }

    @Transactional
    public ProblemReport report(long customerId, long orderId, String description, List<Item> items, Photo photo) {
        Order o = orders.findById(orderId)
                .filter(x -> x.getCustomerId() == customerId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Say what went wrong");
        }
        if (photo != null && !PHOTO_TYPES.contains(photo.contentType())) {
            throw new IllegalArgumentException("The photo must be a JPEG, PNG or WebP picture");
        }
        if (photo != null && photo.bytes().length > MAX_PHOTO_BYTES) {
            throw new IllegalArgumentException("The photo must be at most 5 MB");
        }
        if (problems.existsByOrderId(orderId)) {
            throw new IllegalStateException("A problem with order " + orderId + " was already reported");
        }
        return problems.save(ProblemReport.of(o, description.strip(), items, photo, clock.instant()));
    }

    /** The reports of these orders, by order id. */
    @Transactional(readOnly = true)
    public Map<Long, ProblemReport> ofOrders(List<Long> orderIds) {
        return orderIds.isEmpty() ? Map.of() : problems.findByOrderIdIn(orderIds).stream()
                .collect(Collectors.toMap(ProblemReport::getOrderId, Function.identity()));
    }

    /** Waiting for a decision, oldest first. */
    @Transactional(readOnly = true)
    public List<ProblemReport> pending() {
        return problems.findByStatusOrderByReportedAt(ProblemStatus.PENDING);
    }

    @Transactional(readOnly = true)
    public Order orderOf(ProblemReport r) {
        return orders.findById(r.getOrderId()).orElseThrow(() -> new OrderNotFoundException(r.getOrderId()));
    }

    /** The dishes are refunded on the order's payment; if the gateway declines, nothing is approved. */
    @Transactional
    public ProblemReport approve(long operatorId, long id) {
        ProblemReport r = locked(id);
        if (r.getStatus() != ProblemStatus.PENDING) {
            throw new IllegalStateException("Problem report " + id + " was already " + r.getStatus());
        }
        payments.refundPart(r.getOrderId(), r.getRefundAmount());
        r.approve(operatorId, clock.instant());
        return r;
    }

    @Transactional
    public ProblemReport reject(long operatorId, long id, String reason) {
        ProblemReport r = locked(id);
        r.reject(operatorId, reason, clock.instant());
        return r;
    }

    /** The operator sees any photo; a customer only those of their own reports. */
    @Transactional(readOnly = true)
    public Optional<Photo> photo(long id, long userId, boolean operator) {
        ProblemReport r = problems.findById(id)
                .filter(x -> operator || x.getCustomerId() == userId)
                .orElseThrow(() -> new ProblemNotFoundException(id));
        return Optional.ofNullable(r.getPhoto());
    }

    private ProblemReport locked(long id) {
        return problems.findByIdForUpdate(id).orElseThrow(() -> new ProblemNotFoundException(id));
    }
}
