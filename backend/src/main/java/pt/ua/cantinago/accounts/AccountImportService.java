package pt.ua.cantinago.accounts;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.accounts.AccountCsv.Row;
import pt.ua.cantinago.accounts.ImportError.Code;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;

/**
 * SCRUM-1133: the administrator creates accounts in bulk from a CSV. All or nothing: the rows are
 * checked with the same rules as one account (US1.4) and, if any row is wrong, none is created.
 */
@Service
public class AccountImportService {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int MAX_NAME = 100;
    private static final int MAX_EMAIL = 150;

    private final UserAccountRepository users;
    private final PasswordEncoder passwords;

    public AccountImportService(UserAccountRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    private record Checked(Row row, Set<Role> roles) {}

    @Transactional
    public List<UserAccount> importUsers(long creatorId, List<Row> rows) {
        UserAccount creator = users.findById(creatorId).orElseThrow(() -> new UserNotFoundException(creatorId));
        boolean admin = creator.hasRole(Role.ADMIN);

        List<ImportError> errors = new ArrayList<>();
        List<Checked> valid = new ArrayList<>();
        Set<String> emailsInFile = new HashSet<>();
        for (Row row : rows) {
            int before = errors.size();
            checkName(row, errors);
            checkEmail(row, emailsInFile, errors);
            if (row.password().length() < UserAccount.MIN_PASSWORD) {
                errors.add(new ImportError(row.line(), Code.PASSWORD_TOO_SHORT,
                        "The password needs at least " + UserAccount.MIN_PASSWORD + " characters"));
            }
            Set<Role> roles = roles(row, admin, errors);
            if (errors.size() == before) {
                valid.add(new Checked(row, roles));
            }
        }
        if (!errors.isEmpty()) {
            throw new AccountImportException(errors);
        }

        // BCrypt is slow on purpose; hash the passwords of a large file in parallel.
        List<UserAccount> accounts = valid.parallelStream().map(c -> {
            UserAccount user = new UserAccount(c.row().name(), c.row().email(), c.roles());
            user.setPasswordHash(passwords.encode(c.row().password()));
            user.setCreatedBy(creatorId);
            return user;
        }).toList();
        return users.saveAll(accounts);
    }

    private static void checkName(Row row, List<ImportError> errors) {
        if (row.name().isBlank()) {
            errors.add(new ImportError(row.line(), Code.NAME_MISSING, "The name is missing"));
        } else if (row.name().length() > MAX_NAME) {
            errors.add(new ImportError(row.line(), Code.NAME_TOO_LONG, "The name has more than " + MAX_NAME + " characters"));
        }
    }

    private void checkEmail(Row row, Set<String> emailsInFile, List<ImportError> errors) {
        String email = row.email();
        if (email.length() > MAX_EMAIL || !EMAIL.matcher(email).matches()) {
            errors.add(new ImportError(row.line(), Code.EMAIL_INVALID, "Invalid email " + email));
        } else if (!emailsInFile.add(email.toLowerCase(Locale.ROOT))) {
            errors.add(new ImportError(row.line(), Code.EMAIL_DUPLICATED, "Email " + email + " appears twice in the file"));
        } else if (users.existsByEmailIgnoreCase(email)) {
            errors.add(new ImportError(row.line(), Code.EMAIL_TAKEN, "Email " + email + " is already in use"));
        }
    }

    private static Set<Role> roles(Row row, boolean admin, List<ImportError> errors) {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        for (String name : row.roles().split("\\|")) {
            if (name.isBlank()) {
                continue;
            }
            try {
                roles.add(Role.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException unknown) {
                errors.add(new ImportError(row.line(), Code.ROLE_UNKNOWN, "Unknown role " + name.trim()));
                return roles;
            }
        }
        if (roles.isEmpty()) {
            errors.add(new ImportError(row.line(), Code.ROLES_MISSING, "At least one role is needed"));
        } else if (!admin && !Role.OPERATIONAL.containsAll(roles)) {
            errors.add(new ImportError(row.line(), Code.ROLE_NOT_ASSIGNABLE, "Your role cannot give these roles"));
        }
        return roles;
    }
}
