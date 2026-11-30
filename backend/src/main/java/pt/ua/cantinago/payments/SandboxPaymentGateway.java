package pt.ua.cantinago.payments;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Simulated sandbox gateway: no real money moves (out of scope, 1.2). Accepts every charge and
 * refunds up to what was charged, keeping its ledger in memory.
 */
@Component
public class SandboxPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(SandboxPaymentGateway.class);

    private final Map<String, BigDecimal> refundable = new ConcurrentHashMap<>();

    @Override
    public GatewayResult charge(String reference, BigDecimal amount) {
        String ref = "sbx_" + UUID.randomUUID();
        refundable.put(ref, amount);
        log.info("Sandbox charge {} of {} EUR for {}", ref, amount, reference);
        return GatewayResult.accepted(ref);
    }

    @Override
    public GatewayResult refund(String gatewayRef, BigDecimal amount) {
        BigDecimal left = refundable.get(gatewayRef);
        if (left == null || amount.compareTo(left) > 0) {
            return GatewayResult.declined("nothing to refund on " + gatewayRef);
        }
        refundable.put(gatewayRef, left.subtract(amount));
        String ref = "sbx_r_" + UUID.randomUUID();
        log.info("Sandbox refund {} of {} EUR on {}", ref, amount, gatewayRef);
        return GatewayResult.accepted(ref);
    }
}
