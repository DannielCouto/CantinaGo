package pt.ua.cantinago.payments;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import pt.ua.cantinago.payments.domain.Charge;
import pt.ua.cantinago.payments.domain.ChargeRepository;
import pt.ua.cantinago.payments.domain.ChargeStatus;
import pt.ua.cantinago.payments.domain.ChargeType;

/**
 * Charges for rentals (BR4, BR5). Calls run inside the caller's transaction; if that transaction
 * rolls back after the gateway took money, the charge is refunded so no inconsistent charge is left
 * behind (Product Specs, 4.1).
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentGateway gateway;
    private final ChargeRepository charges;
    private final Clock clock;

    public PaymentService(PaymentGateway gateway, ChargeRepository charges, Clock clock) {
        this.gateway = gateway;
        this.charges = charges;
        this.clock = clock;
    }

    /** BR4: charged when a rental starts. A declined deposit stops the unlock. */
    @Transactional
    public Charge chargeDeposit(long rentalId, BigDecimal amount) {
        if (amount.signum() == 0) {
            return charges.save(Charge.of(ChargeType.DEPOSIT, amount, rentalId, clock.instant(),
                    GatewayResult.accepted(null)));
        }
        GatewayResult result = gateway.charge("rental-" + rentalId + "-deposit", amount);
        if (!result.accepted()) {
            throw new PaymentDeclinedException(result.reason());
        }
        refundIfRolledBack(result.gatewayRef(), amount);
        return charges.save(Charge.of(ChargeType.DEPOSIT, amount, rentalId, clock.instant(), result));
    }

    /** BR4: the deposit goes back at the end of the rental. Idempotent. */
    @Transactional
    public Optional<Charge> refundDeposit(long rentalId) {
        Optional<Charge> deposit = charges.findByRentalIdAndType(rentalId, ChargeType.DEPOSIT)
                .filter(c -> c.getStatus() == ChargeStatus.ACCEPTED);
        if (deposit.isEmpty() || charges.findByRentalIdAndType(rentalId, ChargeType.DEPOSIT_REFUND).isPresent()) {
            return Optional.empty();
        }
        Charge d = deposit.get();
        GatewayResult result = d.getGatewayRef() == null
                ? GatewayResult.accepted(null)
                : gateway.refund(d.getGatewayRef(), d.getAmount());
        return Optional.of(charges.save(
                Charge.of(ChargeType.DEPOSIT_REFUND, d.getAmount(), rentalId, clock.instant(), result)));
    }

    /**
     * BR5: charged at the end of the rental. A declined overtime does not undo the return; it is
     * kept as declined to collect later.
     */
    @Transactional
    public Optional<Charge> chargeOvertime(long rentalId, BigDecimal amount) {
        if (amount.signum() <= 0) {
            return Optional.empty();
        }
        GatewayResult result = gateway.charge("rental-" + rentalId + "-overtime", amount);
        if (result.accepted()) {
            refundIfRolledBack(result.gatewayRef(), amount);
        } else {
            log.warn("Overtime of {} EUR for rental {} declined: {}", amount, rentalId, result.reason());
        }
        return Optional.of(charges.save(Charge.of(ChargeType.OVERTIME, amount, rentalId, clock.instant(), result)));
    }

    /** US3.3: pays an order. A declined payment throws, and the order stays awaiting payment. */
    @Transactional
    public Charge chargeOrder(long orderId, BigDecimal amount) {
        GatewayResult result = gateway.charge("order-" + orderId, amount);
        if (!result.accepted()) {
            throw new PaymentDeclinedException(result.reason());
        }
        refundIfRolledBack(result.gatewayRef(), amount);
        return charges.save(Charge.ofOrder(ChargeType.ORDER, amount, orderId, clock.instant(), result));
    }

    /** SCRUM-58: a tip is charged on its own, after the delivery. A declined tip throws. */
    @Transactional
    public Charge chargeTip(long orderId, BigDecimal amount) {
        GatewayResult result = gateway.charge("order-" + orderId + "-tip", amount);
        if (!result.accepted()) {
            throw new PaymentDeclinedException(result.reason());
        }
        refundIfRolledBack(result.gatewayRef(), amount);
        return charges.save(Charge.ofOrder(ChargeType.TIP, amount, orderId, clock.instant(), result));
    }

    /** US3.4: refunds the payment of a cancelled order. Idempotent. */
    @Transactional
    public Optional<Charge> refundOrder(long orderId) {
        Optional<Charge> paid = charges.findByOrderIdAndType(orderId, ChargeType.ORDER)
                .filter(c -> c.getStatus() == ChargeStatus.ACCEPTED);
        if (paid.isEmpty() || charges.findByOrderIdAndType(orderId, ChargeType.REFUND).isPresent()) {
            return Optional.empty();
        }
        GatewayResult result = gateway.refund(paid.get().getGatewayRef(), paid.get().getAmount());
        return Optional.of(charges.save(
                Charge.ofOrder(ChargeType.REFUND, paid.get().getAmount(), orderId, clock.instant(), result)));
    }

    /**
     * SCRUM-61: refunds part of an order's payment, once. A declined refund throws, so nothing that
     * depends on it is saved.
     */
    @Transactional
    public Charge refundPart(long orderId, BigDecimal amount) {
        Charge paid = charges.findByOrderIdAndType(orderId, ChargeType.ORDER)
                .filter(c -> c.getStatus() == ChargeStatus.ACCEPTED)
                .orElseThrow(() -> new IllegalStateException("Order " + orderId + " has no payment to refund"));
        if (charges.findByOrderIdAndType(orderId, ChargeType.PARTIAL_REFUND).isPresent()
                || charges.findByOrderIdAndType(orderId, ChargeType.REFUND).isPresent()) {
            throw new IllegalStateException("Order " + orderId + " was already refunded");
        }
        GatewayResult result = gateway.refund(paid.getGatewayRef(), amount);
        if (!result.accepted()) {
            throw new PaymentDeclinedException(result.reason());
        }
        return charges.save(Charge.ofOrder(ChargeType.PARTIAL_REFUND, amount, orderId, clock.instant(), result));
    }

    @Transactional(readOnly = true)
    public List<Charge> forRental(long rentalId) {
        return charges.findByRentalIdOrderById(rentalId);
    }

    @Transactional(readOnly = true)
    public List<Charge> forRentals(List<Long> rentalIds) {
        return rentalIds.isEmpty() ? List.of() : charges.findByRentalIdInOrderById(rentalIds);
    }

    private void refundIfRolledBack(String gatewayRef, BigDecimal amount) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    log.warn("Transaction rolled back after charge {}; refunding {} EUR", gatewayRef, amount);
                    gateway.refund(gatewayRef, amount);
                }
            }
        });
    }
}
