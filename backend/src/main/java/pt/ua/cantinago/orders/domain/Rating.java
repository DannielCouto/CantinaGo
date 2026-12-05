package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Instant;

/** How the customer rated a delivery, from 1 to 5 stars (SCRUM-60). */
@Embeddable
public record Rating(
        @Column(name = "rating") Integer stars,
        @Column(name = "rating_comment") String comment,
        @Column(name = "rated_at") Instant ratedAt) {}
