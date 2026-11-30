package pt.ua.cantinago.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;

class DemoPasswordInitializerTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UserAccountRepository users = mock(UserAccountRepository.class);

    @Test
    void setsThePasswordOfSeededAccountsWithoutOne() {
        UserAccount seeded = UserAccount.withId(1L, "Tiago", "tiago@ua.test", Set.of(Role.COURIER));
        when(users.findByPasswordHashIsNull()).thenReturn(List.of(seeded));

        new DemoPasswordInitializer(users, encoder, "demo-password").run(null);

        assertThat(encoder.matches("demo-password", seeded.getPasswordHash())).isTrue();
        verify(users).saveAll(List.of(seeded));
    }

    @Test
    void doesNothingWithoutADemoPassword() {
        new DemoPasswordInitializer(users, encoder, "").run(null);

        verify(users, never()).findByPasswordHashIsNull();
    }
}
