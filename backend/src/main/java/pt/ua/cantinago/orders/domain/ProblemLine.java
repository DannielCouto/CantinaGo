package pt.ua.cantinago.orders.domain;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/** A dish that was missing or wrong, and what it cost (SCRUM-61). */
@Embeddable
public record ProblemLine(long productId, String productName, int quantity, BigDecimal amount) {}
