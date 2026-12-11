package pt.ua.cantinago.accounts.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "users")
public class UserAccount {

    /** Shortest password accepted for a new account (US1.4, SCRUM-1133). */
    public static final int MIN_PASSWORD = 8;

    /** Longest name and email, as the columns of the users table (V3). */
    public static final int MAX_NAME = 100;
    public static final int MAX_EMAIL = 150;

    /** The email rule for every new account, one at a time or from a CSV (SCRUM-1133). */
    public static final String EMAIL_REGEX = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String email;
    private String passwordHash;

    /** SCRUM-1133: id of the account that created this one; null for seeded and self-service accounts. */
    private Long createdBy;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role")
    @Enumerated(EnumType.STRING)
    private Set<Role> roles = new HashSet<>();

    protected UserAccount() {
        // JPA
    }

    public UserAccount(String name, String email, Set<Role> roles) {
        this.name = name;
        this.email = email;
        replaceRoles(roles);
    }

    /** For tests and in-memory use: an account that already has an id. */
    public static UserAccount withId(Long id, String name, String email, Set<Role> roles) {
        UserAccount user = new UserAccount(name, email, roles);
        user.id = id;
        return user;
    }

    public boolean hasRole(Role role) {
        return roles.contains(role);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }

    public Set<Role> getRoles() {
        return Set.copyOf(roles);
    }

    /** A user always keeps at least one role. */
    public void setRoles(Set<Role> newRoles) {
        replaceRoles(newRoles);
    }

    private void replaceRoles(Set<Role> newRoles) {
        if (newRoles == null || newRoles.isEmpty()) {
            throw new IllegalArgumentException("a user needs at least one role");
        }
        roles.clear();
        roles.addAll(EnumSet.copyOf(newRoles));
    }
}
