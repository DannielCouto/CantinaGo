package pt.ua.cantinago.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;

class AccountServiceTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final TokenService tokens = mock(TokenService.class);
    private AccountService accounts;
    private UserAccount tiago;
    private final UserAccount admin = UserAccount.withId(1L, "Administrador", "admin@ua.test", Set.of(Role.ADMIN));
    private final UserAccount marta = UserAccount.withId(2L, "Marta Ribeiro", "marta@ua.test", Set.of(Role.MANAGER));

    @BeforeEach
    void setUp() {
        accounts = new AccountService(users, encoder, tokens);
        tiago = UserAccount.withId(7L, "Tiago Almeida", "tiago@ua.pt", Set.of(Role.COURIER));
        tiago.setPasswordHash(encoder.encode("right-password"));
        when(users.findByEmailIgnoreCase("tiago@ua.pt")).thenReturn(Optional.of(tiago));
        when(users.findByEmailIgnoreCase("nobody@ua.pt")).thenReturn(Optional.empty());
        when(tokens.issue(tiago)).thenReturn("signed-token");
        when(users.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void loginWithRightPasswordReturnsToken() {
        AccountService.Login login = accounts.login("tiago@ua.pt", "right-password");

        assertThat(login.token()).isEqualTo("signed-token");
        assertThat(login.user()).isSameAs(tiago);
    }

    @Test
    void refreshIssuesTokenWithCurrentRolesAndTheSameLoginTime() {
        Instant loggedIn = Instant.parse("2026-12-05T08:00:00Z");
        when(users.findById(7L)).thenReturn(Optional.of(tiago));
        when(tokens.refresh(tiago, loggedIn)).thenReturn("signed-token");

        AccountService.Login login = accounts.refresh(7L, loggedIn);

        assertThat(login.token()).isEqualTo("signed-token");
        assertThat(login.user()).isSameAs(tiago);
    }

    @Test
    void refreshForUnknownUserFails() {
        when(users.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accounts.refresh(99L, Instant.EPOCH)).isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void loginWithWrongPasswordFails() {
        assertThatThrownBy(() -> accounts.login("tiago@ua.pt", "wrong"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginWithUnknownEmailFailsTheSameWay() {
        assertThatThrownBy(() -> accounts.login("nobody@ua.pt", "right-password"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void accountWithoutPasswordCannotLogIn() {
        tiago.setPasswordHash(null);

        assertThatThrownBy(() -> accounts.login("tiago@ua.pt", "right-password"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void emailMatchIsCaseInsensitive() {
        when(users.findByEmailIgnoreCase("Tiago@UA.pt")).thenReturn(Optional.of(tiago));

        assertThat(accounts.login("Tiago@UA.pt", "right-password").token()).isEqualTo("signed-token");
    }

    @Test
    void setRolesReplacesTheRoles() {
        when(users.findById(7L)).thenReturn(Optional.of(tiago));

        UserAccount updated = accounts.setRoles(7L, Set.of(Role.STAFF));

        assertThat(updated.getRoles()).containsExactly(Role.STAFF);
    }

    @Test
    void userMustKeepAtLeastOneRole() {
        when(users.findById(7L)).thenReturn(Optional.of(tiago));

        assertThatThrownBy(() -> accounts.setRoles(7L, Set.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void setRolesOfUnknownUserFails() {
        when(users.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accounts.setRoles(99L, Set.of(Role.STAFF)))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void usersWithRoleFiltersByRole() {
        UserAccount joao = UserAccount.withId(3L, "João", "joao@ua.test", Set.of(Role.TECHNICIAN));
        when(users.findAllByOrderByName()).thenReturn(java.util.List.of(tiago, joao));

        assertThat(accounts.usersWithRole(Role.TECHNICIAN)).containsExactly(joao);
    }

    @Test
    void createUserHashesThePassword() {
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.existsByEmailIgnoreCase("ines@ua.pt")).thenReturn(false);

        UserAccount ines = accounts.createUser(1L, "Inês Carvalho", "ines@ua.pt", "a-password", Set.of(Role.CUSTOMER));

        assertThat(ines.getPasswordHash()).isNotEqualTo("a-password");
        assertThat(encoder.matches("a-password", ines.getPasswordHash())).isTrue();
    }

    @Test
    void createUserWithTakenEmailFails() {
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.existsByEmailIgnoreCase("tiago@ua.pt")).thenReturn(true);

        assertThatThrownBy(() -> accounts.createUser(1L, "Outro", "tiago@ua.pt", "x-password", Set.of(Role.CUSTOMER)))
                .isInstanceOf(EmailTakenException.class);
        verify(users, never()).save(any());
    }

    /** SCRUM-1133: the manager may give every operational role, alone or together. */
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"STAFF", "OPERATOR", "TECHNICIAN", "COURIER"})
    void managerCreatesAccountWithAnOperationalRole(Role role) {
        when(users.findById(2L)).thenReturn(Optional.of(marta));

        UserAccount created = accounts.createUser(2L, "Nova Conta", "nova@ua.test", "a-password", Set.of(role));

        assertThat(created.getRoles()).containsExactly(role);
        assertThat(created.getCreatedBy()).isEqualTo(2L);
    }

    @Test
    void managerCreatesAccountWithSeveralOperationalRoles() {
        when(users.findById(2L)).thenReturn(Optional.of(marta));

        UserAccount created = accounts.createUser(2L, "Nova Conta", "nova@ua.test", "a-password",
                Set.of(Role.STAFF, Role.OPERATOR, Role.TECHNICIAN, Role.COURIER));

        assertThat(created.getRoles()).hasSize(4);
    }

    /** SCRUM-1133: any role outside the operational ones is refused, even next to an allowed one. */
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"MANAGER", "ADMIN", "CUSTOMER"})
    void managerCannotGiveANonOperationalRole(Role role) {
        when(users.findById(2L)).thenReturn(Optional.of(marta));

        assertThatThrownBy(() -> accounts.createUser(2L, "Nova Conta", "nova@ua.test", "a-password",
                        Set.of(Role.STAFF, role)))
                .isInstanceOf(RoleNotAssignableException.class);
        verify(users, never()).save(any());
    }

    /** US1.4: the administrator still creates accounts with any role. */
    @ParameterizedTest
    @EnumSource(Role.class)
    void adminCreatesAccountWithAnyRole(Role role) {
        when(users.findById(1L)).thenReturn(Optional.of(admin));

        UserAccount created = accounts.createUser(1L, "Nova Conta", "nova@ua.test", "a-password", Set.of(role));

        assertThat(created.getRoles()).containsExactly(role);
        assertThat(created.getCreatedBy()).isEqualTo(1L);
    }

    @Test
    void accountsCreatedByListsOnlyTheCreatorsAccounts() {
        UserAccount fernanda = UserAccount.withId(9L, "Fernanda Sousa", "fernanda@ua.test", Set.of(Role.STAFF));
        when(users.findAllByCreatedByOrderByName(2L)).thenReturn(java.util.List.of(fernanda));

        assertThat(accounts.accountsCreatedBy(2L)).containsExactly(fernanda);
    }
}
