package pt.ua.cantinago.accounts.domain;

import java.util.Set;

/** Roles of the platform (Product Specs, 2.4). A user can hold several. */
public enum Role {
    CUSTOMER,
    COURIER,
    STAFF,
    OPERATOR,
    TECHNICIAN,
    MANAGER,
    ADMIN;

    /** SCRUM-1133: the roles a manager may give when creating an account. */
    public static final Set<Role> OPERATIONAL = Set.of(STAFF, OPERATOR, TECHNICIAN, COURIER);
}
