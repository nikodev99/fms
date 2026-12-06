package org.gu.fms.server.billing;

/**
 * How a customer pays the FMS subscription (to Global Underscore). Different from the fleet's own financial
 * accounts. FMS never sees a card number or a Mobile Money PIN: the payment page belongs to the gateway (GU Pay).
 */
public enum PaymentMethod {
    MTN_MOMO(true),
    AIRTEL_MONEY(true),
    CARD(false);

    private final boolean needsPhone;

    PaymentMethod(boolean needsPhone) {
        this.needsPhone = needsPhone;
    }

    /** Mobile Money: the payment request is pushed to this number, where the customer approves it with their PIN. */
    public boolean needsPhone() {
        return needsPhone;
    }
}
