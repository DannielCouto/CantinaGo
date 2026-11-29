package pt.ua.cantinago.payments;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SandboxPaymentGatewayTest {

    private final SandboxPaymentGateway gateway = new SandboxPaymentGateway();

    @Test
    void acceptsChargesWithAUniqueReference() {
        GatewayResult a = gateway.charge("rental-1-deposit", new BigDecimal("10.00"));
        GatewayResult b = gateway.charge("rental-2-deposit", new BigDecimal("10.00"));

        assertThat(a.accepted()).isTrue();
        assertThat(a.gatewayRef()).startsWith("sbx_").isNotEqualTo(b.gatewayRef());
    }

    @Test
    void refundsAKnownCharge() {
        GatewayResult charge = gateway.charge("rental-1-deposit", new BigDecimal("10.00"));

        assertThat(gateway.refund(charge.gatewayRef(), new BigDecimal("10.00")).accepted()).isTrue();
    }

    @Test
    void refusesToRefundMoreThanWasCharged() {
        GatewayResult charge = gateway.charge("rental-1-deposit", new BigDecimal("10.00"));

        assertThat(gateway.refund(charge.gatewayRef(), new BigDecimal("10.01")).accepted()).isFalse();
        assertThat(gateway.refund("sbx_unknown", BigDecimal.ONE).accepted()).isFalse();
    }
}
