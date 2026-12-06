package org.gu.fms.server.billing;

/** No payment gateway on this server (production before GU Pay). Mapped to 503 {@code payment_unavailable}. */
public class BillingUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public BillingUnavailableException() {
        super("Online payment is not available yet");
    }
}
