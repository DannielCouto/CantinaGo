package pt.ua.cantinago.accounts;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param jwtSecret HMAC key for the JWTs, at least 32 bytes. Comes from the environment
 *     ({@code JWT_SECRET}); when it is empty a random key is generated at startup, so tokens stop
 *     working after a restart.
 * @param tokenTtl how long a token is valid
 */
@ConfigurationProperties(prefix = "cantinago.security")
public record SecurityProperties(String jwtSecret, Duration tokenTtl) {}
