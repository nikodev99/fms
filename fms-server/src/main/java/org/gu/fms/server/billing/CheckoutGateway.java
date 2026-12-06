package org.gu.fms.server.billing;

import com.globalunderscore.subscription.core.model.Invoice;

/**
 * Collects the money of a subscription invoice. Two implementations are planned:
 * <ul>
 *   <li>{@link SimulatedCheckoutGateway} (dev profile only): pays at once with a {@code SIM-} reference;</li>
 *   <li>GU Pay (later): returns {@link Status#REDIRECT} to GU Pay's page; GU Pay calls back once the provider has
 *       <em>confirmed</em> the payment, and only then {@code BillingService.recordPayment} activates the plan.</li>
 * </ul>
 * Without any implementation (production today), checkout answers 503 {@code payment_unavailable}.
 */
public interface CheckoutGateway {

    enum Status {
        /** Payment confirmed: the subscription is active. */
        PAID,
        /** The browser must go to {@code redirectUrl} to pay. */
        REDIRECT
    }

    /** @param payerPhone Mobile Money number, null for a card */
    record PaymentRequest(Invoice invoice, PaymentMethod method, String payerPhone, long userId) {
    }

    record Result(Status status, String redirectUrl) {
        public static Result paid() {
            return new Result(Status.PAID, null);
        }

        public static Result redirect(String url) {
            return new Result(Status.REDIRECT, url);
        }
    }

    /** "SIMULATED" or "GU_PAY": shown to the web so it can label a test payment as such. */
    String mode();

    /** Runs inside the checkout transaction. */
    Result start(PaymentRequest request);
}
