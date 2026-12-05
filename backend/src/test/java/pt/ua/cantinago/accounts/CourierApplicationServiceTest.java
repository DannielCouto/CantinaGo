package pt.ua.cantinago.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pt.ua.cantinago.accounts.domain.CourierApplication;
import pt.ua.cantinago.accounts.domain.CourierApplicationRepository;
import pt.ua.cantinago.accounts.domain.CourierApplicationStatus;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;

/** US1.2 and US1.3: applying to be a courier and the service manager's decision (BR11). */
class CourierApplicationServiceTest {

    private static final Instant T = Instant.parse("2026-12-05T10:00:00Z");
    private static final long MARTA = 1L;

    private final CourierApplicationRepository applications = mock(CourierApplicationRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final UsageRulesService rules = mock(UsageRulesService.class);
    private CourierApplicationService service;
    private UserAccount ines;

    @BeforeEach
    void setUp() {
        service = new CourierApplicationService(applications, users, rules, Clock.fixed(T, ZoneOffset.UTC));
        ines = UserAccount.withId(8L, "Inês Carvalho", "ines@ua.test", Set.of(Role.CUSTOMER));
        when(users.findById(8L)).thenReturn(Optional.of(ines));
        when(applications.save(any())).thenAnswer(inv -> inv.getArgument(0));
        trainingRequired(true);
    }

    private void trainingRequired(boolean required) {
        when(rules.current()).thenReturn(
                new UsageRules(120, 20, 15, new BigDecimal("10.00"), 15, new BigDecimal("0.50"), required, 24, 4));
    }

    private CourierApplication pendingOfInes() {
        CourierApplication a = CourierApplication.withId(12L, 8L, "104512", T.minusSeconds(3600));
        when(applications.findLockedById(12L)).thenReturn(Optional.of(a));
        return a;
    }

    @Test
    void applyCreatesPendingApplicationAtClockTime() {
        CourierApplication a = service.apply(8L, "104512");

        assertThat(a.getStatus()).isEqualTo(CourierApplicationStatus.PENDING);
        assertThat(a.getAppliedAt()).isEqualTo(T);
        assertThat(a.getStudentNumber()).isEqualTo("104512");
        assertThat(a.getUserId()).isEqualTo(8L);
    }

    @Test
    void invalidNumberIsRefused() {
        assertThatThrownBy(() -> service.apply(8L, "1234")).isInstanceOf(InvalidStudentNumberException.class);
        verify(applications, never()).save(any());
    }

    @Test
    void courierCannotApply() {
        ines.setRoles(Set.of(Role.CUSTOMER, Role.COURIER));

        assertThatThrownBy(() -> service.apply(8L, "104512")).isInstanceOf(CourierApplicationConflictException.class);
        verify(applications, never()).save(any());
    }

    @Test
    void secondPendingApplicationIsRefused() {
        when(applications.existsByUserIdAndStatus(8L, CourierApplicationStatus.PENDING)).thenReturn(true);

        assertThatThrownBy(() -> service.apply(8L, "104512")).isInstanceOf(CourierApplicationConflictException.class);
        verify(applications, never()).save(any());
    }

    @Test
    void rejectedUserCanApplyAgain() {
        CourierApplication old = CourierApplication.withId(3L, 8L, "104512", T.minusSeconds(86_400));
        old.reject(MARTA, "Número errado", T.minusSeconds(80_000));
        when(applications.findFirstByUserIdOrderByAppliedAtDesc(8L)).thenReturn(Optional.of(old));

        CourierApplication again = service.apply(8L, "104513");

        assertThat(again.getStatus()).isEqualTo(CourierApplicationStatus.PENDING);
        assertThat(again.getStudentNumber()).isEqualTo("104513");
    }

    @Test
    void approveGrantsCourierRoleAndKeepsOthers() {
        pendingOfInes();

        CourierApplication a = service.approve(12L, MARTA, true);

        assertThat(a.getStatus()).isEqualTo(CourierApplicationStatus.APPROVED);
        assertThat(a.getDecidedBy()).isEqualTo(MARTA);
        assertThat(a.getDecidedAt()).isEqualTo(T);
        assertThat(ines.getRoles()).containsExactlyInAnyOrder(Role.CUSTOMER, Role.COURIER);
    }

    @Test
    void approveWithoutTrainingIsRefusedWhenRequired() {
        CourierApplication a = pendingOfInes();

        assertThatThrownBy(() -> service.approve(12L, MARTA, false))
                .isInstanceOf(SafetyTrainingRequiredException.class);
        assertThat(a.getStatus()).isEqualTo(CourierApplicationStatus.PENDING);
        assertThat(ines.getRoles()).containsExactly(Role.CUSTOMER);
    }

    @Test
    void approveWithoutTrainingWhenRuleIsOff() {
        trainingRequired(false);
        pendingOfInes();

        assertThat(service.approve(12L, MARTA, false).getStatus()).isEqualTo(CourierApplicationStatus.APPROVED);
        assertThat(ines.getRoles()).contains(Role.COURIER);
    }

    @Test
    void approveTwiceIsConflict() {
        CourierApplication a = pendingOfInes();
        a.reject(MARTA, "Sem formação", T);

        assertThatThrownBy(() -> service.approve(12L, MARTA, true))
                .isInstanceOf(CourierApplicationConflictException.class);
        assertThat(ines.getRoles()).containsExactly(Role.CUSTOMER);
    }

    @Test
    void rejectKeepsReasonAndGrantsNothing() {
        pendingOfInes();

        CourierApplication a = service.reject(12L, MARTA, "Sem formação");

        assertThat(a.getStatus()).isEqualTo(CourierApplicationStatus.REJECTED);
        assertThat(a.getRejectionReason()).isEqualTo("Sem formação");
        assertThat(ines.getRoles()).containsExactly(Role.CUSTOMER);
    }

    @Test
    void unknownApplicationIsNotFound() {
        when(applications.findLockedById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.approve(99L, MARTA, true))
                .isInstanceOf(CourierApplicationNotFoundException.class);
        assertThatThrownBy(() -> service.reject(99L, MARTA, "x"))
                .isInstanceOf(CourierApplicationNotFoundException.class);
    }
}
