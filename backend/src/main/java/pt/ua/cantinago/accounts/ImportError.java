package pt.ua.cantinago.accounts;

/**
 * SCRUM-1133: a problem in one line of an accounts file. Line 0 is the whole file. The code lets the
 * frontend explain the problem in Portuguese; the message is for logs and API clients.
 */
public record ImportError(int line, Code code, String message) {

    public enum Code {
        HEADER,
        EMPTY,
        TOO_MANY_ROWS,
        COLUMNS,
        NAME_MISSING,
        NAME_TOO_LONG,
        EMAIL_INVALID,
        EMAIL_DUPLICATED,
        EMAIL_TAKEN,
        PASSWORD_TOO_SHORT,
        ROLES_MISSING,
        ROLE_UNKNOWN,
        ROLE_NOT_ASSIGNABLE
    }
}
