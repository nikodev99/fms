package org.gu.fms.server.billing.api;

import com.globalunderscore.subscription.core.model.BillingCycle;
import org.gu.fms.server.billing.BillingPreferenceEntity;
import org.gu.fms.server.billing.PaymentMethod;

import java.time.Instant;
import java.util.List;

/** JSON of the onboarding / subscription-choice endpoints. Plans and prices come from GET /api/subscription/plans. */
public final class BillingApi {

    private BillingApi() {
    }

    // ------------------------------------------------------------------ requests

    /** Free trial, with or without consent to automatic payment when it ends. */
    public record TrialRequest(boolean autoRenew, String plan, BillingCycle billingCycle, PaymentMethod paymentMethod,
                               String payerPhone) {
    }

    /** Pay a plan now. */
    public record CheckoutRequest(String plan, BillingCycle billingCycle, PaymentMethod paymentMethod,
                                  String payerPhone) {
    }

    /** Change the automatic-payment choice later (Settings › Subscription). */
    public record PreferenceRequest(boolean autoRenew, String plan, BillingCycle billingCycle,
                                    PaymentMethod paymentMethod, String payerPhone, Long version) {
    }

    // ------------------------------------------------------------------ views

    public record TrialView(boolean available, String plan, int days) {
    }

    /**
     * @param checkoutMode {@code SIMULATED} (dev: paid at once), {@code GU_PAY} (redirect), {@code UNAVAILABLE}
     *                     (no gateway: only the trial can be chosen)
     */
    public record OptionsView(TrialView trial, List<PaymentMethod> paymentMethods, String checkoutMode,
                              String defaultPayerPhone, PreferenceView preference) {
    }

    public record PreferenceView(boolean autoRenew, String plan, BillingCycle billingCycle, PaymentMethod paymentMethod,
                                 String payerPhone, Instant consentedAt, long version) {
        public static PreferenceView of(BillingPreferenceEntity p) {
            return new PreferenceView(p.isAutoRenew(), p.getPlanCode(), p.getBillingCycle(), p.getPaymentMethod(),
                    p.getPayerPhone(), p.getConsentedAt(), p.getVersion());
        }
    }

    /** {@code status}: PAID (go to the dashboard) or REDIRECT (open {@code redirectUrl}). */
    public record CheckoutView(String status, String redirectUrl, String invoiceNumber, long amount, String currency,
                               String plan, BillingCycle billingCycle) {
    }
}
