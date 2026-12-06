package org.gu.fms.server.billing;

import com.globalunderscore.subscription.core.model.Actor;
import com.globalunderscore.subscription.core.model.BillingCycle;
import com.globalunderscore.subscription.core.model.Invoice;
import com.globalunderscore.subscription.core.model.Plan;
import com.globalunderscore.subscription.core.model.PlanCode;
import com.globalunderscore.subscription.core.model.SubscriberId;
import com.globalunderscore.subscription.core.service.BillingService;
import com.globalunderscore.subscription.core.service.SubscriptionService;
import com.globalunderscore.subscription.core.spi.PlanRepository;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.server.account.UserAccountEntity;
import org.gu.fms.server.account.UserAccountRepository;
import org.gu.fms.server.org.OrganizationRepository;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.billing.api.BillingApi.*;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.platform.security.AuthenticatedUser;
import org.gu.fms.server.tenant.NoTenantException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The owner's first choice after sign-up (ADR SaaS-002): a free trial, optionally with consent to pay
 * automatically when it ends, or a paid plan right away. Also the later change of that consent.
 * <p>
 * All writes lock the organisation row first, so a double click or two owners' tabs cannot start a trial twice or
 * issue two invoices. Subscription states and invoices belong to gu-subscription; this service only orchestrates.
 */
@Service
public class OnboardingService {

    static final String AUDIT_TYPE = "billing_preference";
    private static final String REPLACED = "Remplacée par un autre choix d'abonnement";

    private final SubscriptionService subscriptions;
    private final BillingService billing;
    private final PlanRepository plans;
    private final BillingPreferenceRepository preferences;
    private final UserAccountRepository users;
    private final ObjectProvider<CheckoutGateway> gateways;
    private final BillingProperties properties;
    private final AuditLog audit;
    private final OrganizationRepository organisations;
    private final Clock clock;
    private final String trialPlan;
    private final int trialDays;

    public OnboardingService(SubscriptionService subscriptions, BillingService billing, PlanRepository plans,
                             BillingPreferenceRepository preferences, UserAccountRepository users,
                             ObjectProvider<CheckoutGateway> gateways, BillingProperties properties, AuditLog audit,
                             OrganizationRepository organisations, Clock clock,
                             @Value("${gu.subscription.trial.plan}") String trialPlan,
                             @Value("${gu.subscription.trial.days}") int trialDays) {
        this.subscriptions = subscriptions;
        this.billing = billing;
        this.plans = plans;
        this.preferences = preferences;
        this.users = users;
        this.gateways = gateways;
        this.properties = properties;
        this.audit = audit;
        this.organisations = organisations;
        this.clock = clock;
        this.trialPlan = trialPlan;
        this.trialDays = trialDays;
    }

    @Transactional(readOnly = true)
    public OptionsView options(AuthenticatedUser caller) {
        SubscriberId subscriber = SubscriberId.of(caller.organisationId());
        boolean trialAvailable = trialDays > 0 && subscriptions.find(subscriber).isEmpty();
        CheckoutGateway gateway = gateways.getIfAvailable();
        String phone = users.findById(caller.userId()).map(UserAccountEntity::getPhone).orElse(null);
        return new OptionsView(new TrialView(trialAvailable, trialPlan, trialDays), properties.paymentMethods(),
                gateway == null ? "UNAVAILABLE" : gateway.mode(), phone,
                preferences.findById(caller.organisationId()).map(PreferenceView::of).orElse(null));
    }

    @Transactional
    public PreferenceView startTrial(AuthenticatedUser caller, TrialRequest request) {
        Choice choice = new Choice(request.plan(), request.billingCycle(), request.paymentMethod(), request.payerPhone());
        if (request.autoRenew()) {
            ValidationException.throwIfAny(validate(choice));
        }
        lockOrganisation(caller.organisationId());
        subscriptions.startTrial(SubscriberId.of(caller.organisationId()), Actor.user(Long.toString(caller.userId())));
        Optional<BillingPreferenceEntity> current = preferences.findById(caller.organisationId());
        PreferenceView before = current.map(PreferenceView::of).orElse(null);
        BillingPreferenceEntity preference = current.orElseGet(() -> new BillingPreferenceEntity(caller.organisationId()));
        apply(preference, request.autoRenew(), choice, caller, clock.instant());
        return save(caller, preference, before);
    }

    @Transactional
    public CheckoutView checkout(AuthenticatedUser caller, CheckoutRequest request) {
        CheckoutGateway gateway = gateways.getIfAvailable();
        if (gateway == null) {
            throw new BillingUnavailableException();
        }
        Choice choice = new Choice(request.plan(), request.billingCycle(), request.paymentMethod(), request.payerPhone());
        ValidationException.throwIfAny(validate(choice));
        lockOrganisation(caller.organisationId());

        SubscriberId subscriber = SubscriberId.of(caller.organisationId());
        Actor actor = Actor.user(Long.toString(caller.userId()));
        PlanCode plan = PlanCode.of(choice.plan());
        Invoice invoice = null;
        for (Invoice open : billing.invoices(subscriber)) {
            if (open.status() != Invoice.Status.OPEN || open.purpose() != Invoice.Purpose.NEW_SUBSCRIPTION) {
                continue;
            }
            if (invoice == null && open.planCode().equals(plan) && open.billingCycle() == choice.cycle()) {
                invoice = open;                                // same choice again (retry): same invoice
            } else {
                billing.voidInvoice(open.id(), actor, REPLACED);  // another choice: the old one must not be paid
            }
        }
        if (invoice == null) {
            invoice = billing.issueNewSubscription(subscriber, plan, choice.cycle(), actor);
        }
        CheckoutGateway.Result result = gateway.start(new CheckoutGateway.PaymentRequest(invoice, choice.method(),
                choice.phoneIfNeeded(), caller.userId()));
        return new CheckoutView(result.status().name(), result.redirectUrl(), invoice.number(),
                invoice.amount().amountMinor(), invoice.amount().currency(), plan.value(), choice.cycle());
    }

    @Transactional
    public PreferenceView updatePreference(AuthenticatedUser caller, PreferenceRequest request) {
        Choice choice = new Choice(request.plan(), request.billingCycle(), request.paymentMethod(), request.payerPhone());
        if (request.autoRenew()) {
            ValidationException.throwIfAny(validate(choice));
        }
        lockOrganisation(caller.organisationId());
        Optional<BillingPreferenceEntity> current = preferences.findById(caller.organisationId());
        long expected = request.version() == null ? -1 : request.version();
        if (current.isPresent() && current.get().getVersion() != expected) {
            throw new StaleDataException(AUDIT_TYPE, caller.organisationId(), expected);
        }
        PreferenceView before = current.map(PreferenceView::of).orElse(null);
        BillingPreferenceEntity preference = current.orElseGet(() -> new BillingPreferenceEntity(caller.organisationId()));
        apply(preference, request.autoRenew(), choice, caller, clock.instant());
        return save(caller, preference, before);
    }

    // ------------------------------------------------------------------ internals

    /** What the owner picked. Phone normalised like everywhere else; kept only for Mobile Money. */
    private record Choice(String plan, BillingCycle cycle, PaymentMethod method, String payerPhone) {
        Choice {
            plan = TextRules.normalize(plan);
            payerPhone = TextRules.normalizeSpaces(payerPhone);
        }

        String phoneIfNeeded() {
            return method != null && method.needsPhone() ? payerPhone : null;
        }
    }

    /**
     * A plan that exists and has a price for the cycle (no consent to pay an unknown amount), a method offered on this
     * server, and a valid phone number for Mobile Money.
     */
    private List<FieldError> validate(Choice c) {
        List<FieldError> errors = new ArrayList<>();
        Optional<Plan> plan = Optional.empty();
        if (c.plan() == null) {
            errors.add(FieldError.of("plan", "validation.required"));
        } else {
            try {
                plan = plans.findByCode(PlanCode.of(c.plan())).filter(Plan::active);
            } catch (IllegalArgumentException e) {
                plan = Optional.empty();
            }
            if (plan.isEmpty()) {
                errors.add(FieldError.of("plan", "billing.plan.unknown"));
            }
        }
        if (c.cycle() == null) {
            errors.add(FieldError.of("billingCycle", "validation.required"));
        } else if (plan.isPresent() && plan.get().price(c.cycle()).isEmpty()) {
            errors.add(FieldError.of("billingCycle", "billing.price.missing"));
        }
        if (c.method() == null) {
            errors.add(FieldError.of("paymentMethod", "validation.required"));
        } else if (!properties.paymentMethods().contains(c.method())) {
            errors.add(FieldError.of("paymentMethod", "billing.method.unavailable"));
        } else if (c.method().needsPhone()) {
            TextRules.required(errors, "payerPhone", c.payerPhone());
            TextRules.phone(errors, "payerPhone", c.payerPhone());
        }
        return errors;
    }

    private static void apply(BillingPreferenceEntity preference, boolean autoRenew, Choice choice,
                              AuthenticatedUser caller, Instant now) {
        if (autoRenew) {
            preference.consentToAutoRenew(choice.plan(), choice.cycle(), choice.method(), choice.phoneIfNeeded(),
                    caller.userId(), now);
        } else {
            preference.withdrawAutoRenew(now);
        }
    }

    /** Flushes at once so the version in the answer (and in the audit journal) is the stored one. */
    private PreferenceView save(AuthenticatedUser caller, BillingPreferenceEntity preference, PreferenceView before) {
        PreferenceView after = PreferenceView.of(preferences.saveAndFlush(preference));
        if (before == null) {
            audit.created(AUDIT_TYPE, caller.organisationId(), after);
        } else {
            audit.updated(AUDIT_TYPE, caller.organisationId(), before, after, null);
        }
        return after;
    }

    /** Serialises the subscription choices of one organisation (double click, two tabs). */
    private void lockOrganisation(long organisationId) {
        organisations.lockById(organisationId).orElseThrow(NoTenantException::new);
    }
}
