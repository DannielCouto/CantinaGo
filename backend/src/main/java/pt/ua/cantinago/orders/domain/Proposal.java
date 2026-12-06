package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;

/** An order offered to one courier, who must answer before it expires (US6.1, BR17). */
@Entity
@Table(name = "order_proposals")
public class Proposal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long orderId;
    private long courierId;
    private Instant proposedAt;
    private Instant expiresAt;

    @Enumerated(EnumType.STRING)
    private ProposalStatus status;

    protected Proposal() {
        // JPA
    }

    public static Proposal of(long orderId, long courierId, Instant at, Duration timeLimit) {
        Proposal p = new Proposal();
        p.orderId = orderId;
        p.courierId = courierId;
        p.proposedAt = at;
        p.expiresAt = at.plus(timeLimit);
        p.status = ProposalStatus.ACTIVE;
        return p;
    }

    /** BR17: at exactly the time limit it has expired. */
    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /** Marks an active proposal past its limit as expired; true when it is (or was) expired. */
    public boolean expireIfDue(Instant now) {
        if (status == ProposalStatus.ACTIVE && isExpiredAt(now)) {
            status = ProposalStatus.EXPIRED;
        }
        return status == ProposalStatus.EXPIRED;
    }

    /** SCRUM-44: the courier switched off; the order is free again, also for them later (unlike a refusal). */
    public void withdraw() {
        if (status == ProposalStatus.ACTIVE) {
            status = ProposalStatus.EXPIRED;
        }
    }

    public void accept() {
        status = ProposalStatus.ACCEPTED;
    }

    public void refuse() {
        status = ProposalStatus.REFUSED;
    }

    /** SCRUM-50: the order was taken back from this courier, so it is never proposed to them again. */
    public void takeBack() {
        status = ProposalStatus.REFUSED;
    }

    public Long getId() {
        return id;
    }

    public long getOrderId() {
        return orderId;
    }

    public long getCourierId() {
        return courierId;
    }

    public Instant getProposedAt() {
        return proposedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public ProposalStatus getStatus() {
        return status;
    }
}
