package pt.ua.cantinago.payments;

import java.math.BigDecimal;

/**
 * Port to the payment gateway (Product Specs, 4.1 and 4.3). The adapter in use is the in-process
 * {@link SandboxPaymentGateway}; a Stripe test-mode adapter can replace it without touching the
 * business logic.
 */
public interface PaymentGateway {

    /** Charges {@code amount} EUR. {@code reference} is ours, for the gateway's records. */
    GatewayResult charge(String reference, BigDecimal amount);

    /** Refunds up to the amount of an accepted charge. */
    GatewayResult refund(String gatewayRef, BigDecimal amount);
}
