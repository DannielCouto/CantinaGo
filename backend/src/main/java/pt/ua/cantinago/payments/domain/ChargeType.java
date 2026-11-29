package pt.ua.cantinago.payments.domain;

/** Kinds of charge (Product Specs, 3.1). Order, tip and refund come with the order stories. */
public enum ChargeType {
    DEPOSIT,
    DEPOSIT_REFUND,
    OVERTIME,
    ORDER,
    TIP,
    REFUND
}
