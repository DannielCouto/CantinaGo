package pt.ua.cantinago.accounts;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;

/**
 * The seeded synthetic accounts (Product Specs, 3.4) have no password in the migration, so no
 * credential lives in the code. When {@code DEMO_PASSWORD} is set, those accounts get it at
 * startup; otherwise they cannot log in.
 */
@Component
public class DemoPasswordInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoPasswordInitializer.class);

    private final UserAccountRepository users;
    private final PasswordEncoder passwords;
    private final String demoPassword;

    public DemoPasswordInitializer(UserAccountRepository users, PasswordEncoder passwords,
            @Value("${cantinago.demo-password:}") String demoPassword) {
        this.users = users;
        this.passwords = passwords;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (demoPassword == null || demoPassword.isBlank()) {
            return;
        }
        List<UserAccount> seeded = users.findByPasswordHashIsNull();
        String hash = passwords.encode(demoPassword);
        seeded.forEach(u -> u.setPasswordHash(hash));
        users.saveAll(seeded);
        log.info("Set the demo password on {} seeded accounts", seeded.size());
    }
}
