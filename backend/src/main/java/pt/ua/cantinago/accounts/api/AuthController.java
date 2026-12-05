package pt.ua.cantinago.accounts.api;

import jakarta.validation.Valid;
import java.time.Instant;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.TokenService;

/** US1.1: log in with the university account (simulated: email and password). */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AccountService accounts;

    public AuthController(AccountService accounts) {
        this.accounts = accounts;
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}

    public record LoginResponse(String token, UserDto user) {}

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        AccountService.Login login = accounts.login(req.email(), req.password());
        return new LoginResponse(login.token(), UserDto.from(login.user()));
    }

    /**
     * A new token with the current roles, so a newly approved courier needs no new login (US1.3).
     * Tokens from before "auth_time" existed count from when they were issued.
     */
    @PostMapping("/refresh")
    public LoginResponse refresh(@AuthenticationPrincipal Jwt jwt) {
        Instant authTime = jwt.getClaimAsInstant(TokenService.AUTH_TIME);
        AccountService.Login login = accounts.refresh(Long.parseLong(jwt.getSubject()),
                authTime != null ? authTime : jwt.getIssuedAt());
        return new LoginResponse(login.token(), UserDto.from(login.user()));
    }
}
