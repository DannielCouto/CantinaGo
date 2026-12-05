package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;

/** A problem the courier reported while having the order in hand (SCRUM-62). */
@Embeddable
public record Incident(
        @Enumerated(EnumType.STRING) @Column(name = "incident_kind") IncidentKind kind,
        @Column(name = "incident_description") String description,
        @Column(name = "incident_at") Instant reportedAt) {}
