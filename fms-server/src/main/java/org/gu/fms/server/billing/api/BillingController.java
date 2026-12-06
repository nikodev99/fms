package org.gu.fms.server.billing.api;

import org.gu.fms.server.billing.OnboardingService;
import org.gu.fms.server.platform.security.AuthenticatedUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Subscription choice and payment: the owner only (403 {@code access_denied} for any other role, enforced here and
 * not only by hiding the screen).
 * <pre>
 * GET  /api/billing/options      trial availability, payment methods, checkout mode, current preference
 * POST /api/billing/trial        201 preference      starts the trial (409 subscription_exists if already chosen)
 * POST /api/billing/checkout     200 CheckoutView    PAID (dev simulation) or REDIRECT (GU Pay, later)
 * PUT  /api/billing/preference   200 preference      automatic payment on/off (version required)
 * </pre>
 * Plans, features, limits and prices: GET /api/subscription/plans (gu-subscription).
 */
@RestController
@RequestMapping("/api/billing")
@PreAuthorize("hasRole('OWNER')")
public class BillingController {

    private final OnboardingService onboarding;

    public BillingController(OnboardingService onboarding) {
        this.onboarding = onboarding;
    }

    @GetMapping("/options")
    public BillingApi.OptionsView options() {
        return onboarding.options(AuthenticatedUser.current());
    }

    @PostMapping("/trial")
    @ResponseStatus(HttpStatus.CREATED)
    public BillingApi.PreferenceView startTrial(@RequestBody BillingApi.TrialRequest request) {
        return onboarding.startTrial(AuthenticatedUser.current(), request);
    }

    @PostMapping("/checkout")
    public BillingApi.CheckoutView checkout(@RequestBody BillingApi.CheckoutRequest request) {
        return onboarding.checkout(AuthenticatedUser.current(), request);
    }

    @PutMapping("/preference")
    public BillingApi.PreferenceView updatePreference(@RequestBody BillingApi.PreferenceRequest request) {
        return onboarding.updatePreference(AuthenticatedUser.current(), request);
    }
}
