package pt.ua.cantinago.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import pt.ua.cantinago.payments.domain.Charge;
import pt.ua.cantinago.payments.domain.ChargeRepository;
import pt.ua.cantinago.payments.domain.ChargeStatus;
import pt.ua.cantinago.payments.domain.ChargeType;

class PaymentServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-24T12:00:00Z");
    private static final BigDecimal TEN = new BigDecimal("10.00");

    private final PaymentGateway gateway = mock(PaymentGateway.class);
    private final ChargeRepository charges = mock(ChargeRepository.class);
    private PaymentService payments;

    @BeforeEach
    void setUp() {
        payments = new PaymentService(gateway, charges, Clock.fixed(NOW, ZoneOffset.UTC));
        when(charges.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void br4DepositIsChargedOnTheGateway() {
        when(gateway.charge("rental-21-deposit", TEN)).thenReturn(GatewayResult.accepted("sbx_1"));

        Charge c = payments.chargeDeposit(21L, TEN);

        assertThat(c.getType()).isEqualTo(ChargeType.DEPOSIT);
        assertThat(c.getStatus()).isEqualTo(ChargeStatus.ACCEPTED);
        assertThat(c.getGatewayRef()).isEqualTo("sbx_1");
        assertThat(c.getAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void declinedDepositStopsTheUnlock() {
        when(gateway.charge(anyString(), any())).thenReturn(GatewayResult.declined("card declined"));

        assertThatThrownBy(() -> payments.chargeDeposit(21L, TEN)).isInstanceOf(PaymentDeclinedException.class);
    }

    @Test
    void zeroDepositSkipsTheGateway() {
        payments.chargeDeposit(21L, BigDecimal.ZERO);

        verify(gateway, never()).charge(anyString(), any());
    }

    @Test
    void br4DepositIsRefundedAtTheEnd() {
        Charge deposit = Charge.of(ChargeType.DEPOSIT, TEN, 21L, NOW, GatewayResult.accepted("sbx_1"));
        when(charges.findByRentalIdAndType(21L, ChargeType.DEPOSIT)).thenReturn(Optional.of(deposit));
        when(charges.findByRentalIdAndType(21L, ChargeType.DEPOSIT_REFUND)).thenReturn(Optional.empty());
        when(gateway.refund("sbx_1", TEN)).thenReturn(GatewayResult.accepted("sbx_r1"));

        Optional<Charge> refund = payments.refundDeposit(21L);

        assertThat(refund).get().extracting(Charge::getType).isEqualTo(ChargeType.DEPOSIT_REFUND);
        assertThat(refund.get().getAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void depositIsRefundedOnlyOnce() {
        Charge deposit = Charge.of(ChargeType.DEPOSIT, TEN, 21L, NOW, GatewayResult.accepted("sbx_1"));
        when(charges.findByRentalIdAndType(21L, ChargeType.DEPOSIT)).thenReturn(Optional.of(deposit));
        when(charges.findByRentalIdAndType(21L, ChargeType.DEPOSIT_REFUND)).thenReturn(
                Optional.of(Charge.of(ChargeType.DEPOSIT_REFUND, TEN, 21L, NOW, GatewayResult.accepted("sbx_r1"))));

        assertThat(payments.refundDeposit(21L)).isEmpty();
        verify(gateway, never()).refund(anyString(), any());
    }

    @Test
    void br5OvertimeIsCharged() {
        when(gateway.charge("rental-21-overtime", new BigDecimal("1.00"))).thenReturn(GatewayResult.accepted("sbx_2"));

        Optional<Charge> c = payments.chargeOvertime(21L, new BigDecimal("1.00"));

        assertThat(c).get().extracting(Charge::getStatus).isEqualTo(ChargeStatus.ACCEPTED);
    }

    @Test
    void noOvertimeNoCharge() {
        assertThat(payments.chargeOvertime(21L, new BigDecimal("0.00"))).isEmpty();
        verify(gateway, never()).charge(anyString(), any());
    }

    /** A declined overtime does not undo the return; it stays recorded as declined, to collect later. */
    @Test
    void declinedOvertimeIsRecorded() {
        when(gateway.charge(anyString(), any())).thenReturn(GatewayResult.declined("insufficient funds"));

        Optional<Charge> c = payments.chargeOvertime(21L, new BigDecimal("0.50"));

        assertThat(c).get().extracting(Charge::getStatus).isEqualTo(ChargeStatus.DECLINED);
    }

    /** 4.1: if the surrounding transaction rolls back after the gateway took the money, it is given back. */
    @Test
    void chargeIsRefundedWhenTheTransactionRollsBack() {
        TransactionSynchronizationManager.initSynchronization();
        when(gateway.charge(anyString(), any())).thenReturn(GatewayResult.accepted("sbx_1"));
        when(gateway.refund("sbx_1", TEN)).thenReturn(GatewayResult.accepted("sbx_r1"));

        payments.chargeDeposit(21L, TEN);
        List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
        syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verify(gateway).refund("sbx_1", TEN);
    }

    @Test
    void committedChargeIsKept() {
        TransactionSynchronizationManager.initSynchronization();
        when(gateway.charge(anyString(), any())).thenReturn(GatewayResult.accepted("sbx_1"));

        payments.chargeDeposit(21L, TEN);
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));

        verify(gateway, never()).refund(anyString(), any());
    }

    /** US3.4 */
    @Test
    void cancelledOrderIsRefundedOnce() {
        Charge paid = Charge.ofOrder(ChargeType.ORDER, new BigDecimal("6.00"), 101L, NOW, GatewayResult.accepted("sbx_o"));
        when(charges.findByOrderIdAndType(101L, ChargeType.ORDER)).thenReturn(Optional.of(paid));
        when(charges.findByOrderIdAndType(101L, ChargeType.REFUND)).thenReturn(Optional.empty());
        when(gateway.refund("sbx_o", new BigDecimal("6.00"))).thenReturn(GatewayResult.accepted("sbx_r"));

        assertThat(payments.refundOrder(101L)).get().extracting(Charge::getType).isEqualTo(ChargeType.REFUND);

        when(charges.findByOrderIdAndType(101L, ChargeType.REFUND)).thenReturn(Optional.of(paid));
        assertThat(payments.refundOrder(101L)).isEmpty();
    }

    /** SCRUM-58: a tip is its own charge on the order. */
    @Test
    void aTipIsChargedOnItsOwn() {
        when(charges.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(gateway.charge("order-101-tip", new BigDecimal("1.00"))).thenReturn(GatewayResult.accepted("sbx_t"));

        Charge c = payments.chargeTip(101L, new BigDecimal("1.00"));

        assertThat(c.getType()).isEqualTo(ChargeType.TIP);
        assertThat(c.getAmount()).isEqualByComparingTo("1.00");
        assertThat(c.getOrderId()).isEqualTo(101L);
    }

    @Test
    void aDeclinedTipThrowsAndIsNotSaved() {
        when(gateway.charge(any(), any())).thenReturn(GatewayResult.declined("no funds"));

        assertThatThrownBy(() -> payments.chargeTip(101L, new BigDecimal("1.00")))
                .isInstanceOf(PaymentDeclinedException.class);
        verify(charges, never()).save(any());
    }

    /** SCRUM-61: part of an order is refunded once, on the order's own payment. */
    @Test
    void partOfAnOrderIsRefunded() {
        Charge paid = Charge.ofOrder(ChargeType.ORDER, new BigDecimal("6.00"), 101L, NOW, GatewayResult.accepted("sbx_o"));
        when(charges.findByOrderIdAndType(101L, ChargeType.ORDER)).thenReturn(Optional.of(paid));
        when(charges.findByOrderIdAndType(101L, ChargeType.PARTIAL_REFUND)).thenReturn(Optional.empty());
        when(charges.findByOrderIdAndType(101L, ChargeType.REFUND)).thenReturn(Optional.empty());
        when(charges.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(gateway.refund("sbx_o", new BigDecimal("0.80"))).thenReturn(GatewayResult.accepted("sbx_r"));

        Charge c = payments.refundPart(101L, new BigDecimal("0.80"));

        assertThat(c.getType()).isEqualTo(ChargeType.PARTIAL_REFUND);
        assertThat(c.getAmount()).isEqualByComparingTo("0.80");
        assertThat(c.getOrderId()).isEqualTo(101L);
    }

    @Test
    void partialRefundOnlyOnce() {
        Charge paid = Charge.ofOrder(ChargeType.ORDER, new BigDecimal("6.00"), 101L, NOW, GatewayResult.accepted("sbx_o"));
        when(charges.findByOrderIdAndType(101L, ChargeType.ORDER)).thenReturn(Optional.of(paid));
        when(charges.findByOrderIdAndType(101L, ChargeType.PARTIAL_REFUND)).thenReturn(Optional.of(paid));

        assertThatThrownBy(() -> payments.refundPart(101L, new BigDecimal("0.80")))
                .isInstanceOf(IllegalStateException.class);
        verify(gateway, never()).refund(anyString(), any());
    }

    @Test
    void anUnpaidOrderHasNothingToRefund() {
        when(charges.findByOrderIdAndType(101L, ChargeType.ORDER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> payments.refundPart(101L, new BigDecimal("0.80")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aDeclinedPartialRefundThrows() {
        Charge paid = Charge.ofOrder(ChargeType.ORDER, new BigDecimal("6.00"), 101L, NOW, GatewayResult.accepted("sbx_o"));
        when(charges.findByOrderIdAndType(101L, ChargeType.ORDER)).thenReturn(Optional.of(paid));
        when(charges.findByOrderIdAndType(101L, ChargeType.PARTIAL_REFUND)).thenReturn(Optional.empty());
        when(charges.findByOrderIdAndType(101L, ChargeType.REFUND)).thenReturn(Optional.empty());
        when(gateway.refund(anyString(), any())).thenReturn(GatewayResult.declined("gateway down"));

        assertThatThrownBy(() -> payments.refundPart(101L, new BigDecimal("0.80")))
                .isInstanceOf(PaymentDeclinedException.class);
    }
}
