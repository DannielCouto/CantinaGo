package pt.ua.cantinago.payments;

/** Answer of the payment gateway. {@code gatewayRef} identifies an accepted operation. */
public record GatewayResult(boolean accepted, String gatewayRef, String reason) {

    public static GatewayResult accepted(String gatewayRef) {
        return new GatewayResult(true, gatewayRef, null);
    }

    public static GatewayResult declined(String reason) {
        return new GatewayResult(false, null, reason);
    }
}
