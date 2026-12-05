package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.orders.domain.Photo;
import pt.ua.cantinago.orders.domain.ProblemReport;
import pt.ua.cantinago.orders.domain.ProblemReport.Item;
import pt.ua.cantinago.orders.domain.ProblemReportRepository;
import pt.ua.cantinago.orders.domain.ProblemStatus;
import pt.ua.cantinago.payments.PaymentDeclinedException;
import pt.ua.cantinago.payments.PaymentService;

/** SCRUM-61 */
class ProblemServiceTest {

    private static final long INES = 7L;
    private static final long SOFIA = 4L;
    private static final Instant NOW = Instant.parse("2026-11-24T14:00:00Z");
    private static final List<Item> SOUP = List.of(new Item(20L, 1));

    private final OrderRepository orders = mock(OrderRepository.class);
    private final ProblemReportRepository problems = mock(ProblemReportRepository.class);
    private final PaymentService payments = mock(PaymentService.class);
    private final ProblemService service =
            new ProblemService(orders, problems, payments, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void setUp() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        ReflectionTestUtils.setField(o, "id", 101L);
        when(orders.findById(101L)).thenReturn(Optional.of(o));
        when(problems.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private ProblemReport pending() {
        ProblemReport r = service.report(INES, 101L, "Faltou", SOUP, null);
        ReflectionTestUtils.setField(r, "id", 9L);
        when(problems.findByIdForUpdate(9L)).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void theCustomerReportsNow() {
        ProblemReport r = service.report(INES, 101L, "Faltou", SOUP, new Photo(new byte[] {1, 2}, "image/png"));

        assertThat(r.getReportedAt()).isEqualTo(NOW);
        assertThat(r.getRefundAmount()).isEqualByComparingTo("4.50");
        assertThat(r.getPhoto().contentType()).isEqualTo("image/png");
    }

    @Test
    void onlyOnTheirOwnOrder() {
        assertThatThrownBy(() -> service.report(8L, 101L, "x", SOUP, null)).isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void oneReportPerOrder() {
        when(problems.existsByOrderId(101L)).thenReturn(true);

        assertThatThrownBy(() -> service.report(INES, 101L, "x", SOUP, null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theDescriptionIsRequired() {
        assertThatThrownBy(() -> service.report(INES, 101L, " ", SOUP, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"image/svg+xml", "text/html", "application/pdf"})
    void onlyPictures(String type) {
        assertThatThrownBy(() -> service.report(INES, 101L, "x", SOUP, new Photo(new byte[] {1}, type)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** Boundary: 5 MB. */
    @Test
    void photosUpTo5Mb() {
        int max = 5 * 1024 * 1024;
        assertThat(service.report(INES, 101L, "x", SOUP, new Photo(new byte[max], "image/jpeg"))).isNotNull();
        when(problems.existsByOrderId(101L)).thenReturn(false);
        assertThatThrownBy(() -> service.report(INES, 101L, "x", SOUP, new Photo(new byte[max + 1], "image/jpeg")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void approvingRefundsTheDishes() {
        ProblemReport r = pending();

        service.approve(SOFIA, 9L);

        assertThat(r.getStatus()).isEqualTo(ProblemStatus.APPROVED);
        verify(payments).refundPart(101L, new BigDecimal("4.50"));
    }

    @Test
    void aDeclinedRefundIsNotApproved() {
        ProblemReport r = pending();
        when(payments.refundPart(anyLong(), any())).thenThrow(new PaymentDeclinedException("gateway down"));

        assertThatThrownBy(() -> service.approve(SOFIA, 9L)).isInstanceOf(PaymentDeclinedException.class);
        assertThat(r.getStatus()).isEqualTo(ProblemStatus.PENDING);
    }

    @Test
    void anApprovedReportIsNotRefundedAgain() {
        pending();
        service.approve(SOFIA, 9L);

        assertThatThrownBy(() -> service.approve(SOFIA, 9L)).isInstanceOf(IllegalStateException.class);
        verify(payments).refundPart(101L, new BigDecimal("4.50"));
    }

    @Test
    void rejectingRefundsNothing() {
        ProblemReport r = pending();

        service.reject(SOFIA, 9L, "Estava tudo no saco");

        assertThat(r.getStatus()).isEqualTo(ProblemStatus.REJECTED);
        verify(payments, never()).refundPart(anyLong(), any());
    }

    @Test
    void theCustomerSeesOnlyTheirOwnPhoto() {
        ProblemReport r = service.report(INES, 101L, "x", SOUP, new Photo(new byte[] {1}, "image/png"));
        when(problems.findById(9L)).thenReturn(Optional.of(r));

        assertThat(service.photo(9L, INES, false)).isPresent();
        assertThatThrownBy(() -> service.photo(9L, 8L, false)).isInstanceOf(ProblemNotFoundException.class);
        assertThat(service.photo(9L, SOFIA, true)).isPresent();
    }
}
