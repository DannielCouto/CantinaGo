package pt.ua.cantinago.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class CourierApplicationTest {

    private static final Instant APPLIED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant DECIDED = Instant.parse("2026-12-02T09:30:00Z");

    @Test
    void newApplicationIsPending() {
        CourierApplication a = new CourierApplication(8L, "104512", APPLIED);

        assertThat(a.getStatus()).isEqualTo(CourierApplicationStatus.PENDING);
        assertThat(a.getUserId()).isEqualTo(8L);
        assertThat(a.getStudentNumber()).isEqualTo("104512");
        assertThat(a.getAppliedAt()).isEqualTo(APPLIED);
        assertThat(a.getDecidedAt()).isNull();
        assertThat(a.getDecidedBy()).isNull();
    }

    @Test
    void approveRecordsWhoAndWhen() {
        CourierApplication a = new CourierApplication(8L, "104512", APPLIED);

        a.approve(5L, DECIDED);

        assertThat(a.getStatus()).isEqualTo(CourierApplicationStatus.APPROVED);
        assertThat(a.getDecidedBy()).isEqualTo(5L);
        assertThat(a.getDecidedAt()).isEqualTo(DECIDED);
        assertThat(a.getRejectionReason()).isNull();
    }

    @Test
    void rejectKeepsTheReason() {
        CourierApplication a = new CourierApplication(8L, "104512", APPLIED);

        a.reject(5L, "Sem formação", DECIDED);

        assertThat(a.getStatus()).isEqualTo(CourierApplicationStatus.REJECTED);
        assertThat(a.getRejectionReason()).isEqualTo("Sem formação");
        assertThat(a.getDecidedBy()).isEqualTo(5L);
        assertThat(a.getDecidedAt()).isEqualTo(DECIDED);
    }

    @Test
    void cannotDecideTwice() {
        CourierApplication a = new CourierApplication(8L, "104512", APPLIED);
        a.approve(5L, DECIDED);

        assertThatThrownBy(() -> a.approve(5L, DECIDED)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> a.reject(5L, "x", DECIDED)).isInstanceOf(IllegalStateException.class);
        assertThat(a.getStatus()).isEqualTo(CourierApplicationStatus.APPROVED);
    }
}
