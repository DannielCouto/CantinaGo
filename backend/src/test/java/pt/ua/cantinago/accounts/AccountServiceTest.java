package pt.ua.cantinago.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
        when(users.existsByEmailIgnoreCase("ines@ua.pt")).thenReturn(false);

        UserAccount ines = accounts.createUser("Inês Carvalho", "ines@ua.pt", "a-password", Set.of(Role.CUSTOMER));

        assertThat(ines.getPasswordHash()).isNotEqualTo("a-password");
        assertThat(encoder.matches("a-password", ines.getPasswordHash())).isTrue();
    }

    @Test
    void createUserWithTakenEmailFails() {
        when(users.existsByEmailIgnoreCase("tiago@ua.pt")).thenReturn(true);

        assertThatThrownBy(() -> accounts.createUser("Outro", "tiago@ua.pt", "x-password", Set.of(Role.CUSTOMER)))
                .isInstanceOf(EmailTakenException.class);
    }
}
