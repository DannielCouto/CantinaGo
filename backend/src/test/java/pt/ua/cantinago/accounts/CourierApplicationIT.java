package pt.ua.cantinago.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import pt.ua.cantinago.accounts.domain.CourierApplication;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.accounts.domain.UserAccountRepository;

/** Migration V13 and the courier applications against PostgreSQL (US1.2, US1.3). */
@SpringBootTest(properties = {"cantinago.mqtt.enabled=false"})
@Testcontainers
class CourierApplicationIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private CourierApplicationService applications;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM courier_applications WHERE user_id = (SELECT id FROM users WHERE email = 'rui@ua.test')");
        UserAccount rui = users.findByEmailIgnoreCase("rui@ua.test").orElseThrow();
        rui.setRoles(Set.of(Role.CUSTOMER));
        users.save(rui);
    }

    private long rui() {
        return users.findByEmailIgnoreCase("rui@ua.test").orElseThrow().getId();
    }

    @Test
    void migrationSeedsThreePendingApplications() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM courier_applications WHERE status = 'PENDING'",
                Integer.class)).isEqualTo(3);
    }

    @Test
    void secondPendingForSameUserViolatesUniqueIndex() {
        String insert = "INSERT INTO courier_applications (user_id, student_number, status, applied_at)"
                + " VALUES (?, '104512', 'PENDING', now())";
        jdbc.update(insert, rui());

        assertThatThrownBy(() -> jdbc.update(insert, rui())).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void approveAddsCourierRoleInDatabase() {
        CourierApplication applied = applications.apply(rui(), "104512");
        long marta = users.findByEmailIgnoreCase("marta@ua.test").orElseThrow().getId();

        applications.approve(applied.getId(), marta, true);

        assertThat(users.findById(rui()).orElseThrow().getRoles()).contains(Role.COURIER, Role.CUSTOMER);
        assertThat(jdbc.queryForObject("SELECT status FROM courier_applications WHERE id = ?", String.class,
                applied.getId())).isEqualTo("APPROVED");
    }
}
