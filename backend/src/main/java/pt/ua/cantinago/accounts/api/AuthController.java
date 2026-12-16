package pt.ua.cantinago.accounts.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Autenticação", description = "Início de sessão e renovação do token JWT (US1.1, US1.5)")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AccountService accounts;

    public AuthController(AccountService accounts) {
        this.accounts = accounts;
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}

    public record LoginResponse(String token, UserDto user) {}

    @Operation(summary = "Iniciar sessão",
            description = "Troca o email e a palavra-passe da conta da universidade (simulada) por um token JWT "
                    + "e devolve os dados do utilizador.")
    @ApiResponse(responseCode = "200", description = "Sessão iniciada")
    @ApiResponse(responseCode = "401", description = "Email ou palavra-passe errados")
    @SecurityRequirements
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        AccountService.Login login = accounts.login(req.email(), req.password());
        return new LoginResponse(login.token(), UserDto.from(login.user()));
    }

    /**
     * A new token with the current roles, so a newly approved courier needs no new login (US1.3).
     * Tokens from before "auth_time" existed count from when they were issued.
     */
    @Operation(summary = "Renovar o token",
            description = "Devolve um token novo com os papéis atuais, para que um estafeta acabado de aprovar "
                    + "não tenha de voltar a iniciar sessão (US1.3). Recusado se a sessão original for demasiado "
                    + "antiga.")
    @ApiResponse(responseCode = "200", description = "Token renovado")
    @ApiResponse(responseCode = "401", description = "Token inválido, ou sessão original demasiado antiga")
    @PostMapping("/refresh")
    public LoginResponse refresh(@AuthenticationPrincipal Jwt jwt) {
        Instant authTime = jwt.getClaimAsInstant(TokenService.AUTH_TIME);
        AccountService.Login login = accounts.refresh(Long.parseLong(jwt.getSubject()),
                authTime != null ? authTime : jwt.getIssuedAt());
        return new LoginResponse(login.token(), UserDto.from(login.user()));
    }
}
