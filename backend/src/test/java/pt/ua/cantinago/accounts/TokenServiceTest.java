package pt.ua.cantinago.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;

class TokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-24T10:00:00Z");
    private static final SecurityProperties PROPS =
            new SecurityProperties("0123456789abcdef0123456789abcdef", Duration.ofHours(8));

    private final UserAccount tiago = UserAccount.withId(
            7L, "Tiago Almeida", "tiago@ua.pt", Set.of(Role.COURIER, Role.CUSTOMER));

    @Test
    void tokenCarriesUserIdAndRoles() {
        TokenService tokens = new TokenService(SecurityConfig.jwtEncoder(PROPS), PROPS, fixed(NOW));

        String token = tokens.issue(tiago);
        Jwt jwt = decoderAt(NOW.plusSeconds(60)).decode(token);

        assertThat(jwt.getSubject()).isEqualTo("7");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactlyInAnyOrder("COURIER", "CUSTOMER");
        assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(8)));
    }

    @Test
    void tokenIsRejectedAfterItExpires() {
        TokenService tokens = new TokenService(SecurityConfig.jwtEncoder(PROPS), PROPS, fixed(NOW));
        String token = tokens.issue(tiago);

        JwtDecoder later = decoderAt(NOW.plus(Duration.ofHours(8)).plus(Duration.ofMinutes(2)));

        assertThatThrownBy(() -> later.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        SecurityProperties other = new SecurityProperties("ffffffffffffffffffffffffffffffff", Duration.ofHours(8));
        String forged = new TokenService(SecurityConfig.jwtEncoder(other), other, fixed(NOW)).issue(tiago);

        assertThatThrownBy(() -> decoderAt(NOW).decode(forged)).isInstanceOf(Exception.class);
    }

    private static JwtDecoder decoderAt(Instant instant) {
        return SecurityConfig.jwtDecoder(PROPS, fixed(instant));
    }

    private static Clock fixed(Instant instant) {
        return Clock.fixed(instant, ZoneOffset.UTC);
    }
}
