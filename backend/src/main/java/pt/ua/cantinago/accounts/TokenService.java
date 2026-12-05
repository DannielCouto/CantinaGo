package pt.ua.cantinago.accounts;

import java.time.Clock;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import pt.ua.cantinago.accounts.domain.UserAccount;

/**
 * Issues the bearer tokens (US1.1). The subject is the user id; the roles go in "roles", and the
 * time the user logged in goes in "auth_time" so that refreshes cannot keep a session alive forever.
 */
@Service
public class TokenService {

    static final String ISSUER = "cantinago";
    public static final String AUTH_TIME = "auth_time";

    private final JwtEncoder encoder;
    private final SecurityProperties props;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, SecurityProperties props, Clock clock) {
        this.encoder = encoder;
        this.props = props;
        this.clock = clock;
    }

    /** A token for a user who has just logged in. */
    public String issue(UserAccount user) {
        Instant now = clock.instant();
        return encode(user, now, now, now.plus(props.tokenTtl()));
    }

    /**
     * A token with the user's current roles for a session that started at {@code authTime}. It never
     * lasts past the maximum session age; from that moment on the refresh is refused.
     */
    public String refresh(UserAccount user, Instant authTime) {
        Instant now = clock.instant();
        Instant sessionEnd = authTime.plus(props.sessionMaxAge());
        if (!now.isBefore(sessionEnd)) {
            throw new SessionTooOldException();
        }
        Instant expiry = now.plus(props.tokenTtl());
        return encode(user, now, authTime, expiry.isBefore(sessionEnd) ? expiry : sessionEnd);
    }

    private String encode(UserAccount user, Instant now, Instant authTime, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(AUTH_TIME, authTime.getEpochSecond())
                .claim("name", user.getName())
                .claim("roles", user.getRoles().stream().map(Enum::name).sorted().toList())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
