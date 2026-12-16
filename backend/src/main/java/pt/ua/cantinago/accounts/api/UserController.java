package pt.ua.cantinago.accounts.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import pt.ua.cantinago.ApiRoles;
import pt.ua.cantinago.accounts.AccountCsv;
import pt.ua.cantinago.accounts.AccountImportService;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.UserNotFoundException;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;

/**
 * US1.4: the platform administrator manages accounts and roles; SCRUM-1133: the manager creates
 * accounts for the operational roles. Access rules in SecurityConfig.
 */
@Tag(name = "Utilizadores",
        description = "Contas e papéis: o administrador gere todas; a gestora cria contas operacionais "
                + "(US1.4, SCRUM-1133)")
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final AccountService accounts;
    private final AccountImportService importer;

    public UserController(AccountService accounts, AccountImportService importer) {
        this.accounts = accounts;
        this.importer = importer;
    }

    public record CreateUserRequest(
            @NotBlank @Size(max = UserAccount.MAX_NAME) String name,
            @NotBlank @Size(max = UserAccount.MAX_EMAIL) @Pattern(regexp = UserAccount.EMAIL_REGEX) String email,
            @NotBlank @Size(min = UserAccount.MIN_PASSWORD) String password,
            @NotEmpty Set<Role> roles) {}

    public record RolesRequest(@NotEmpty Set<Role> roles) {}

    @Operation(summary = "O meu perfil",
            description = "Os dados e os papéis do utilizador do token.")
    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal Jwt jwt) {
        long id = Long.parseLong(jwt.getSubject());
        return accounts.findById(id).map(UserDto::from).orElseThrow(() -> new UserNotFoundException(id));
    }

    @Operation(summary = "Listar utilizadores (US1.4)")
    @ApiRoles("ADMIN")
    @GetMapping
    public List<UserDto> list() {
        return accounts.listUsers().stream().map(UserDto::from).toList();
    }

    /** US1.4 and SCRUM-1133: the administrator, or the manager for the operational roles. */
    @Operation(summary = "Criar conta (US1.4, SCRUM-1133)",
            description = "O administrador cria contas com qualquer papel; a gestora do serviço só com papéis "
                + "operacionais.")
    @ApiResponse(responseCode = "201", description = "Conta criada")
    @ApiResponse(responseCode = "403",
            description = "Papel sem acesso, ou papel que a gestora não pode atribuir")
    @ApiResponse(responseCode = "409", description = "Já existe uma conta com este email")
    @ApiRoles({"ADMIN", "MANAGER"})
    @PostMapping
    public ResponseEntity<UserDto> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateUserRequest req) {
        UserAccount user = accounts.createUser(
                Long.parseLong(jwt.getSubject()), req.name(), req.email(), req.password(), req.roles());
        return ResponseEntity.created(URI.create("/api/users/" + user.getId())).body(UserDto.from(user));
    }

    /**
     * SCRUM-1133: the administrator creates accounts in bulk from a CSV (header
     * name,email,password,roles). All or nothing; errors come back by line. ADMIN only (SecurityConfig).
     */
    @Operation(summary = "Importar contas de um CSV (SCRUM-1133)",
            description = "Cria contas em lote a partir de um CSV com o cabeçalho name,email,password,roles. "
                + "Tudo ou nada: se uma linha falhar, nenhuma conta é criada e os erros vêm por linha.")
    @ApiResponse(responseCode = "201", description = "Contas criadas")
    @ApiResponse(responseCode = "400", description = "CSV inválido; o detalhe indica as linhas com erro")
    @ApiRoles("ADMIN")
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<UserDto>> importCsv(@AuthenticationPrincipal Jwt jwt,
            @RequestParam("file") MultipartFile file) throws IOException {
        List<AccountCsv.Row> rows = AccountCsv.parse(AccountCsv.decode(file.getBytes()));
        List<UserAccount> created = importer.importUsers(Long.parseLong(jwt.getSubject()), rows);
        return ResponseEntity.status(HttpStatus.CREATED).body(created.stream().map(UserDto::from).toList());
    }

    /** SCRUM-1133: the accounts the caller created. */
    @Operation(summary = "Contas que criei (SCRUM-1133)")
    @ApiRoles({"ADMIN", "MANAGER"})
    @GetMapping("/created")
    public List<UserDto> created(@AuthenticationPrincipal Jwt jwt) {
        return accounts.accountsCreatedBy(Long.parseLong(jwt.getSubject())).stream().map(UserDto::from).toList();
    }

    @Operation(summary = "Alterar os papéis de uma conta (US1.4)")
    @ApiRoles("ADMIN")
    @PutMapping("/{id}/roles")
    public UserDto setRoles(@PathVariable long id, @Valid @RequestBody RolesRequest req) {
        return UserDto.from(accounts.setRoles(id, req.roles()));
    }
}
