package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Instant;

/** Who closed an order in the courier's place, why and when (SCRUM-62). */
@Embeddable
public record Assistance(
        @Column(name = "assisted_by") Long operatorId,
        @Column(name = "assistance_reason") String reason,
        @Column(name = "assisted_at") Instant at) {}
