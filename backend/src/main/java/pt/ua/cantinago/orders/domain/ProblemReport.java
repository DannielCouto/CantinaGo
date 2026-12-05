package pt.ua.cantinago.orders.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** SCRUM-61: dishes of a delivered order that were missing or wrong, for a refund the assistance decides. */
@Entity
@Table(name = "problem_reports")
public class ProblemReport {

    /** A dish of the order and how many of it. */
    public record Item(long productId, int quantity) {}

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long orderId;
    private long customerId;
    private String description;

    private byte[] photo;

    private String photoType;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "problem_report_lines", joinColumns = @JoinColumn(name = "report_id"))
    @OrderColumn(name = "position")
    private List<ProblemLine> lines = new ArrayList<>();

    private BigDecimal refundAmount;

    @Enumerated(EnumType.STRING)
    private ProblemStatus status;

    private Instant reportedAt;
    private Long decidedBy;
    private Instant decidedAt;
    private String rejectionReason;

    protected ProblemReport() {
        // JPA
    }

    public static ProblemReport of(Order order, String description, List<Item> items, Photo photo, Instant at) {
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new IllegalStateException("Order " + order.getId() + " has not been delivered");
        }
        if (items.isEmpty()) {
            throw new IllegalArgumentException("Choose at least one dish");
        }
        Set<Long> seen = new HashSet<>();
        List<ProblemLine> lines = items.stream().map(i -> {
            if (!seen.add(i.productId())) {
                throw new IllegalArgumentException("Each dish only once");
            }
            OrderLine ordered = order.getLines().stream().filter(l -> l.productId() == i.productId()).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Product " + i.productId() + " is not in the order"));
            if (i.quantity() < 1 || i.quantity() > ordered.quantity()) {
                throw new IllegalArgumentException("Between 1 and " + ordered.quantity() + " of " + ordered.productName());
            }
            return new ProblemLine(ordered.productId(), ordered.productName(), i.quantity(),
                    ordered.unitPrice().multiply(BigDecimal.valueOf(i.quantity())));
        }).toList();
        ProblemReport r = new ProblemReport();
        r.orderId = order.getId();
        r.customerId = order.getCustomerId();
        r.description = description;
        r.lines = new ArrayList<>(lines);
        r.refundAmount = lines.stream().map(ProblemLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (photo != null) {
            r.photo = photo.bytes();
            r.photoType = photo.contentType();
        }
        r.status = ProblemStatus.PENDING;
        r.reportedAt = at;
        return r;
    }

    public void approve(long operator, Instant at) {
        decide(operator, at);
        status = ProblemStatus.APPROVED;
    }

    public void reject(long operator, String reason, Instant at) {
        decide(operator, at);
        rejectionReason = reason;
        status = ProblemStatus.REJECTED;
    }

    private void decide(long operator, Instant at) {
        if (status != ProblemStatus.PENDING) {
            throw new IllegalStateException("Problem report " + id + " was already " + status);
        }
        decidedBy = operator;
        decidedAt = at;
    }

    public Long getId() {
        return id;
    }

    public long getOrderId() {
        return orderId;
    }

    public long getCustomerId() {
        return customerId;
    }

    public String getDescription() {
        return description;
    }

    /** Null without a photo. */
    public Photo getPhoto() {
        return photo == null ? null : new Photo(photo, photoType);
    }

    public boolean hasPhoto() {
        return photoType != null;
    }

    public List<ProblemLine> getLines() {
        return List.copyOf(lines);
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public ProblemStatus getStatus() {
        return status;
    }

    public Instant getReportedAt() {
        return reportedAt;
    }

    public Long getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }
}
