package pt.ua.cantinago.accounts.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.UserNotFoundException;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;

/** US1.4: the platform administrator manages accounts and roles. Access rules in SecurityConfig. */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final AccountService accounts;

    public UserController(AccountService accounts) {
        this.accounts = accounts;
    }

    public record CreateUserRequest(
            @NotBlank String name,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8) String password,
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

    @PostMapping
    public ResponseEntity<UserDto> create(@Valid @RequestBody CreateUserRequest req) {
        UserAccount user = accounts.createUser(req.name(), req.email(), req.password(), req.roles());
        return ResponseEntity.created(URI.create("/api/users/" + user.getId())).body(UserDto.from(user));
    }

    @PutMapping("/{id}/roles")
    public UserDto setRoles(@PathVariable long id, @Valid @RequestBody RolesRequest req) {
        return UserDto.from(accounts.setRoles(id, req.roles()));
    }
}
