package pt.ua.cantinago.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import pt.ua.cantinago.accounts.AccountCsv.Row;
import pt.ua.cantinago.accounts.ImportError.Code;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;

/** SCRUM-1133: the administrator creates accounts in bulk; any error and nothing is created. */
class AccountImportServiceTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final AccountImportService importer = new AccountImportService(users, encoder);

    private final UserAccount admin = UserAccount.withId(1L, "Administrador", "admin@ua.test", Set.of(Role.ADMIN));
    private final UserAccount marta = UserAccount.withId(2L, "Marta Ribeiro", "marta@ua.test", Set.of(Role.MANAGER));

    @BeforeEach
    void setUp() {
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.findById(2L)).thenReturn(Optional.of(marta));
        when(users.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(users.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createsEveryAccountWithItsRolesHashedPasswordAndCreator() {
        List<UserAccount> created = importer.importUsers(1L, List.of(
                row(2, "Rita Nunes", "rita@ua.test", "a-password", "TECHNICIAN"),
                row(3, "Rui Matos", "rui2@ua.test", "b-password", "STAFF|COURIER")));

        assertThat(created).extracting(UserAccount::getEmail).containsExactly("rita@ua.test", "rui2@ua.test");
        assertThat(created.get(1).getRoles()).containsExactlyInAnyOrder(Role.STAFF, Role.COURIER);
        assertThat(created).allSatisfy(u -> assertThat(u.getCreatedBy()).isEqualTo(1L));
        assertThat(encoder.matches("a-password", created.get(0).getPasswordHash())).isTrue();
    }

    /** US1.4: the administrator gives any role, also in bulk. */
    @Test
    void adminGivesAnyRoleAndRoleNamesIgnoreCaseAndSpaces() {
        List<UserAccount> created = importer.importUsers(1L, List.of(
                row(2, "Nova Gestora", "gestora@ua.test", "a-password", " manager | Admin ")));

        assertThat(created.get(0).getRoles()).containsExactlyInAnyOrder(Role.MANAGER, Role.ADMIN);
    }

    /** Boundary of the password rule: 8 characters is accepted... */
    @Test
    void passwordWithEightCharactersIsAccepted() {
        assertThat(importer.importUsers(1L, List.of(row(2, "Rita Nunes", "rita@ua.test", "12345678", "STAFF"))))
                .hasSize(1);
    }

    /** ...and 7 is refused. */
    @Test
    void passwordWithSevenCharactersIsRefused() {
        assertErrors(List.of(row(2, "Rita Nunes", "rita@ua.test", "1234567", "STAFF")),
                tuple(2, Code.PASSWORD_TOO_SHORT));
    }

    /** The password is not trimmed, but only spaces is refused, as @NotBlank does in POST /api/users. */
    @Test
    void passwordOfOnlySpacesIsRefused() {
        assertErrors(List.of(row(2, "Rita Nunes", "rita@ua.test", "        ", "STAFF")),
                tuple(2, Code.PASSWORD_TOO_SHORT));
    }

    @Test
    void reportsEveryInvalidFieldWithItsLine() {
        assertErrors(List.of(
                        row(2, "", "rita@ua.test", "a-password", "STAFF"),
                        row(3, "Rui Matos", "not-an-email", "a-password", "STAFF"),
                        row(4, "Ana Sousa", "ana@ua.test", "a-password", ""),
                        row(5, "Ana Sousa", "ana2@ua.test", "a-password", "STAFF|BOSS")),
                tuple(2, Code.NAME_MISSING),
                tuple(3, Code.EMAIL_INVALID),
                tuple(4, Code.ROLES_MISSING),
                tuple(5, Code.ROLE_UNKNOWN));
    }

    /** Same email rule as POST /api/users (UserAccount.EMAIL_REGEX): the domain needs a dot. */
    @Test
    void emailWithoutDotInTheDomainIsRefused() {
        assertErrors(List.of(row(2, "Rita Nunes", "rita@ua", "a-password", "STAFF")),
                tuple(2, Code.EMAIL_INVALID));
    }

    @Test
    void emailAlreadyRegisteredIsRefused() {
        when(users.existsByEmailIgnoreCase("fernanda@ua.test")).thenReturn(true);

        assertErrors(List.of(row(2, "Fernanda Sousa", "fernanda@ua.test", "a-password", "STAFF")),
                tuple(2, Code.EMAIL_TAKEN));
    }

    @Test
    void sameEmailTwiceInTheFileIsRefusedOnTheSecondLine() {
        assertErrors(List.of(
                        row(2, "Rita Nunes", "rita@ua.test", "a-password", "STAFF"),
                        row(3, "Rita N.", "RITA@ua.test", "b-password", "TECHNICIAN")),
                tuple(3, Code.EMAIL_DUPLICATED));
    }

    /** All or nothing: one bad line and not even the good lines are saved. */
    @Test
    void oneErrorAndNoAccountIsCreated() {
        assertThatThrownBy(() -> importer.importUsers(1L, List.of(
                        row(2, "Rita Nunes", "rita@ua.test", "a-password", "STAFF"),
                        row(3, "Rui Matos", "rui2@ua.test", "short", "STAFF"))))
                .isInstanceOf(AccountImportException.class);

        verify(users, never()).saveAll(any());
        verify(users, never()).save(any());
    }

    /** The import follows the same rule as one account: only the administrator gives any role. */
    @Test
    void aNonAdminCreatorCannotGiveManagementRoles() {
        assertThatThrownBy(() -> importer.importUsers(2L, List.of(
                        row(2, "Novo Admin", "novo@ua.test", "a-password", "ADMIN"))))
                .isInstanceOfSatisfying(AccountImportException.class, e -> assertThat(e.errors())
                        .extracting(ImportError::line, ImportError::code)
                        .containsExactly(tuple(2, Code.ROLE_NOT_ASSIGNABLE)));
    }

    private void assertErrors(List<Row> rows, org.assertj.core.groups.Tuple... expected) {
        assertThatThrownBy(() -> importer.importUsers(1L, rows))
                .isInstanceOfSatisfying(AccountImportException.class, e -> assertThat(e.errors())
                        .extracting(ImportError::line, ImportError::code)
                        .containsExactly(expected));
        verify(users, never()).saveAll(any());
    }

    private static Row row(int line, String name, String email, String password, String roles) {
        return new Row(line, name, email, password, roles);
    }
}
