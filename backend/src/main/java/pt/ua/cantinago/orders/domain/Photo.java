package pt.ua.cantinago.orders.domain;

import java.util.Arrays;
import java.util.Objects;

/** A picture the customer sends with a problem report (SCRUM-61). */
public record Photo(byte[] bytes, String contentType) {

    @Override
    public boolean equals(Object o) {
        return o instanceof Photo p && Arrays.equals(bytes, p.bytes) && Objects.equals(contentType, p.contentType);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(bytes) + Objects.hashCode(contentType);
    }

    @Override
    public String toString() {
        return "Photo[" + contentType + ", " + bytes.length + " bytes]";
    }
}
