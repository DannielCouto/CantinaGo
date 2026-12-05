package pt.ua.cantinago.accounts;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;

/** Accounts and roles (US1.1, US1.4). */
@Service
public class AccountService {

    private final UserAccountRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;

    public AccountService(UserAccountRepository users, PasswordEncoder passwords, TokenService tokens) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    public record Login(String token, UserAccount user) {}

    @Transactional(readOnly = true)
    public Login login(String email, String password) {
        UserAccount user = users.findByEmailIgnoreCase(email)
                .filter(u -> u.getPasswordHash() != null)
                .filter(u -> passwords.matches(password, u.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);
        return new Login(tokens.issue(user), user);
    }

    /** A new token with the user's current roles, e.g. after a courier application is approved. */
    @Transactional(readOnly = true)
    public Login refresh(long userId, Instant authTime) {
        UserAccount user = users.findById(userId).orElseThrow(() -> new UserNotFoundException(userId));
        return new Login(tokens.refresh(user, authTime), user);
    }

    @Transactional(readOnly = true)
    public Optional<UserAccount> findById(long id) {
        return users.findById(id);
    }

    @Transactional(readOnly = true)
    public List<UserAccount> listUsers() {
        return users.findAllByOrderByName();
    }

    @Transactional(readOnly = true)
    public List<UserAccount> usersWithRole(Role role) {
        return users.findAllByOrderByName().stream().filter(u -> u.hasRole(role)).toList();
    }

    @Transactional
    public UserAccount createUser(String name, String email, String password, Set<Role> roles) {
        if (users.existsByEmailIgnoreCase(email)) {
            throw new EmailTakenException(email);
        }
        UserAccount user = new UserAccount(name, email, roles);
        user.setPasswordHash(passwords.encode(password));
        return users.save(user);
    }

    @Transactional
    public UserAccount setRoles(long id, Set<Role> roles) {
        UserAccount user = users.findById(id).orElseThrow(() -> new UserNotFoundException(id));
        user.setRoles(roles);
        return users.save(user);
    }
}
