package pt.ua.cantinago.acceptance;

import java.math.BigDecimal;
import pt.ua.cantinago.payments.GatewayResult;
import pt.ua.cantinago.payments.PaymentGateway;
import pt.ua.cantinago.payments.SandboxPaymentGateway;

/** The sandbox gateway, with a switch the scenarios flip to make it decline charges. */
public class SwitchablePaymentGateway implements PaymentGateway {

    private final SandboxPaymentGateway sandbox = new SandboxPaymentGateway();
    private volatile boolean declining;

    public void decline(boolean on) {
        declining = on;
    }

    @Override
    public GatewayResult charge(String reference, BigDecimal amount) {
        return declining ? GatewayResult.declined("declined by the test") : sandbox.charge(reference, amount);
    }

    @Override
    public GatewayResult refund(String gatewayRef, BigDecimal amount) {
        return sandbox.refund(gatewayRef, amount);
    }
}
