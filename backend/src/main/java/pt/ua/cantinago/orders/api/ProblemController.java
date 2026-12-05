package pt.ua.cantinago.orders.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.orders.ProblemService;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.Photo;
import pt.ua.cantinago.orders.domain.ProblemLine;
import pt.ua.cantinago.orders.domain.ProblemReport;
import pt.ua.cantinago.orders.domain.ProblemReport.Item;
import pt.ua.cantinago.orders.domain.ProblemStatus;

/** SCRUM-61: the customer reports a problem with a photo; the operator refunds the dishes or not. */
@RestController
public class ProblemController {

    private final ProblemService problems;
    private final AccountService accounts;

    public ProblemController(ProblemService problems, AccountService accounts) {
        this.problems = problems;
        this.accounts = accounts;
    }

    public record ItemRequest(@NotNull Long productId, int quantity) {}

    public record ReportRequest(@NotBlank @Size(max = 500) String description,
            @NotEmpty List<@Valid ItemRequest> items) {}

    public record RejectRequest(@NotBlank @Size(max = 300) String reason) {}

    public record ProblemDto(Long id, long orderId, ProblemStatus status, String description, List<ProblemLine> lines,
            BigDecimal refundAmount, boolean hasPhoto, Instant reportedAt, String rejectionReason) {

        static ProblemDto from(ProblemReport r) {
            return new ProblemDto(r.getId(), r.getOrderId(), r.getStatus(), r.getDescription(), r.getLines(),
                    r.getRefundAmount(), r.hasPhoto(), r.getReportedAt(), r.getRejectionReason());
        }
    }

    /** What the operator needs to decide: the order, whose it is, the dishes and the photo. */
    public record PendingDto(Long id, long orderId, String vendorName, String customerName, String customerEmail,
            Instant deliveredAt, String description, List<ProblemLine> lines, BigDecimal refundAmount,
            boolean hasPhoto, Instant reportedAt) {}

    @PostMapping(value = "/api/orders/{id}/problem", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ProblemDto> report(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestPart("report") ReportRequest req,
            @RequestPart(value = "photo", required = false) MultipartFile photo) throws IOException {
        List<Item> items = req.items().stream().map(i -> new Item(i.productId(), i.quantity())).toList();
        Photo picture = photo == null || photo.isEmpty() ? null : new Photo(photo.getBytes(), photo.getContentType());
        ProblemReport r = problems.report(userId(jwt), id, req.description(), items, picture);
        return ResponseEntity.created(URI.create("/api/orders/" + id + "/problem")).body(ProblemDto.from(r));
    }

    @GetMapping("/api/assistance/problems")
    @PreAuthorize("hasRole('OPERATOR')")
    public List<PendingDto> pending() {
        return problems.pending().stream().map(r -> {
            Order o = problems.orderOf(r);
            Optional<UserAccount> customer = accounts.findById(r.getCustomerId());
            return new PendingDto(r.getId(), r.getOrderId(), o.getVendorName(),
                    customer.map(UserAccount::getName).orElse(""), customer.map(UserAccount::getEmail).orElse(""),
                    o.getDeliveredAt(), r.getDescription(), r.getLines(), r.getRefundAmount(), r.hasPhoto(),
                    r.getReportedAt());
        }).toList();
    }

    @PostMapping("/api/assistance/problems/{id}/approve")
    @PreAuthorize("hasRole('OPERATOR')")
    public ProblemDto approve(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ProblemDto.from(problems.approve(userId(jwt), id));
    }

    @PostMapping("/api/assistance/problems/{id}/reject")
    @PreAuthorize("hasRole('OPERATOR')")
    public ProblemDto reject(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody RejectRequest req) {
        return ProblemDto.from(problems.reject(userId(jwt), id, req.reason()));
    }

    /** Served with its own picture type only (the service accepts no other), never sniffed. */
    @GetMapping("/api/problems/{id}/photo")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'OPERATOR')")
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal Jwt jwt, Authentication auth, @PathVariable long id) {
        boolean operator = auth.getAuthorities().stream().anyMatch(a -> "ROLE_OPERATOR".equals(a.getAuthority()));
        return problems.photo(id, userId(jwt), operator)
                .map(p -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(p.contentType()))
                        .header("X-Content-Type-Options", "nosniff")
                        .header("Content-Disposition", "inline")
                        .body(p.bytes()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
