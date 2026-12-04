package pt.ua.cantinago.accounts.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * A student's application to be a courier (US1.2). It stays pending until the service manager
 * approves or rejects it (US1.3, BR11); only approval makes the user a courier.
 */
@Entity
@Table(name = "courier_applications")
public class CourierApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private String studentNumber;

    @Enumerated(EnumType.STRING)
    private CourierApplicationStatus status;

    private Instant appliedAt;
    private Instant decidedAt;
    private Long decidedBy;
    private String rejectionReason;

    protected CourierApplication() {
        // JPA
    }

    public CourierApplication(long userId, String studentNumber, Instant appliedAt) {
        this.userId = userId;
        this.studentNumber = studentNumber;
        this.appliedAt = appliedAt;
        this.status = CourierApplicationStatus.PENDING;
    }

    /** For tests and in-memory use: an application that already has an id. */
    public static CourierApplication withId(Long id, long userId, String studentNumber, Instant appliedAt) {
        CourierApplication application = new CourierApplication(userId, studentNumber, appliedAt);
        application.id = id;
        return application;
    }

    public void approve(long managerId, Instant at) {
        decide(CourierApplicationStatus.APPROVED, managerId, at);
    }

    public void reject(long managerId, String reason, Instant at) {
        decide(CourierApplicationStatus.REJECTED, managerId, at);
        this.rejectionReason = reason;
    }

    private void decide(CourierApplicationStatus outcome, long managerId, Instant at) {
        if (status != CourierApplicationStatus.PENDING) {
            throw new IllegalStateException("application " + id + " was already decided: " + status);
        }
        this.status = outcome;
        this.decidedBy = managerId;
        this.decidedAt = at;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getStudentNumber() {
        return studentNumber;
    }

    public CourierApplicationStatus getStatus() {
        return status;
    }

    public Instant getAppliedAt() {
        return appliedAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public Long getDecidedBy() {
        return decidedBy;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }
}
