package pt.ua.cantinago.rentals.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class ReservationTest {

    private static final Instant CREATED = Instant.parse("2026-11-24T10:00:00Z");

    private Reservation reservation() {
        return new Reservation(6L, 7L, "EB-07", CREATED, Duration.ofMinutes(15));
    }

    /** BR6: a reservation holds for 15 minutes; at exactly 15 minutes it has expired. */
    @ParameterizedTest(name = "after {0} -> expired={1}")
    @CsvSource({"PT14M59S, false", "PT15M, true", "PT16M, true"})
    void br6ExpiresAfterTheWindow(Duration elapsed, boolean expired) {
        assertThat(reservation().isExpiredAt(CREATED.plus(elapsed))).isEqualTo(expired);
    }

    @Test
    void expiresAtIsCreationPlusTheWindow() {
        assertThat(reservation().getExpiresAt()).isEqualTo(Instant.parse("2026-11-24T10:15:00Z"));
    }

    @Test
    void anActiveReservationCanEndOnlyOnce() {
        Reservation r = reservation();
        r.cancel();

        assertThat(r.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThatThrownBy(r::expire).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(r::convert).isInstanceOf(IllegalStateException.class);
    }
}
