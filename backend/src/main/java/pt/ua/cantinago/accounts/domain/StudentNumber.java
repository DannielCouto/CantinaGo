package pt.ua.cantinago.accounts.domain;

import java.util.regex.Pattern;

/** BR11: a UA student number has 5 or 6 digits. Only the format is checked, not the student. */
public final class StudentNumber {

    private static final Pattern FORMAT = Pattern.compile("[0-9]{5,6}");

    private StudentNumber() {}

    public static boolean isValid(String number) {
        return number != null && FORMAT.matcher(number).matches();
    }
}
