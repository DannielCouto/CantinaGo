package pt.ua.cantinago.orders.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Problemas e reembolsos",
        description = "O cliente reporta um problema com fotografia e o operador reembolsa ou não (SCRUM-61)")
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

    @Operation(summary = "Reportar problema com a encomenda (SCRUM-61)",
            description = "multipart/form-data com a parte report (JSON: descrição e pratos em falta) e, "
                + "opcionalmente, photo (JPEG ou PNG, até 5 MB).")
    @ApiResponse(responseCode = "201", description = "Problema reportado")
    @ApiResponse(responseCode = "400",
            description = "Pedido inválido, ou fotografia demasiado grande ou de tipo não aceite")
    @ApiResponse(responseCode = "409",
            description = "A encomenda não foi entregue ou já tem um problema reportado")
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

    @Operation(summary = "Problemas por decidir (SCRUM-61)",
            description = "Com a encomenda, o cliente, os pratos e se há fotografia.")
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

    @Operation(summary = "Aprovar reembolso (SCRUM-61)",
            description = "Reembolsa os pratos indicados.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "O problema já foi decidido")
    @PostMapping("/api/assistance/problems/{id}/approve")
    @PreAuthorize("hasRole('OPERATOR')")
    public ProblemDto approve(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ProblemDto.from(problems.approve(userId(jwt), id));
    }

    @Operation(summary = "Recusar reembolso (SCRUM-61)",
            description = "O motivo é mostrado ao cliente.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "409", description = "O problema já foi decidido")
    @PostMapping("/api/assistance/problems/{id}/reject")
    @PreAuthorize("hasRole('OPERATOR')")
    public ProblemDto reject(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody RejectRequest req) {
        return ProblemDto.from(problems.reject(userId(jwt), id, req.reason()));
    }

    /** Served with its own picture type only (the service accepts no other), never sniffed. */
    @Operation(summary = "Fotografia do problema (SCRUM-61)",
            description = "O cliente vê a sua; o operador vê todas.")
    @ApiResponse(responseCode = "200", description = "A fotografia",
            content = @Content(mediaType = "image/*", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "404", description = "Problema sem fotografia, ou de outro cliente")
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
