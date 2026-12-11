package pt.ua.cantinago.accounts.api;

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

    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal Jwt jwt) {
        long id = Long.parseLong(jwt.getSubject());
        return accounts.findById(id).map(UserDto::from).orElseThrow(() -> new UserNotFoundException(id));
    }

    @GetMapping
    public List<UserDto> list() {
        return accounts.listUsers().stream().map(UserDto::from).toList();
    }

    /** US1.4 and SCRUM-1133: the administrator, or the manager for the operational roles. */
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
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<UserDto>> importCsv(@AuthenticationPrincipal Jwt jwt,
            @RequestParam("file") MultipartFile file) throws IOException {
        List<AccountCsv.Row> rows = AccountCsv.parse(AccountCsv.decode(file.getBytes()));
        List<UserAccount> created = importer.importUsers(Long.parseLong(jwt.getSubject()), rows);
        return ResponseEntity.status(HttpStatus.CREATED).body(created.stream().map(UserDto::from).toList());
    }

    /** SCRUM-1133: the accounts the caller created. */
    @GetMapping("/created")
    public List<UserDto> created(@AuthenticationPrincipal Jwt jwt) {
        return accounts.accountsCreatedBy(Long.parseLong(jwt.getSubject())).stream().map(UserDto::from).toList();
    }

    @PutMapping("/{id}/roles")
    public UserDto setRoles(@PathVariable long id, @Valid @RequestBody RolesRequest req) {
        return UserDto.from(accounts.setRoles(id, req.roles()));
    }
}
