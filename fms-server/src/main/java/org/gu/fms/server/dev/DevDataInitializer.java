package org.gu.fms.server.dev;

import com.globalunderscore.subscription.core.model.Actor;
import com.globalunderscore.subscription.core.model.BillingCycle;
import com.globalunderscore.subscription.core.model.Plan;
import com.globalunderscore.subscription.core.model.SubscriberId;
import com.globalunderscore.subscription.core.service.SubscriptionService;
import com.globalunderscore.subscription.core.spi.PlanRepository;
import com.globalunderscore.subscription.core.model.Money;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.gu.fms.server.account.*;
import org.gu.fms.server.org.OrganisationDefaults;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationRepository;
import org.gu.fms.server.platform.security.PasswordHasher;
import org.gu.fms.server.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

/**
 * DEV ONLY, run at startup, idempotent:
 * <ul>
 *   <li>a demo organisation with a verified owner account (application-dev.yml: fms.dev.*), default settings
 *       and categories, and a 15-day Standard trial, to sign in without going through the e-mails;</li>
 *   <li>PLACEHOLDER prices on the plans that have none, so the payment screen can be tried. They are not the
 *       commercial prices (not decided) and exist only in the development database.</li>
 * </ul>
 * New sign-ups go through the real flow (Mailpit shows the e-mails: http://localhost:8025).
 */
@Component
@Profile("dev")
public class DevDataInitializer implements ApplicationRunner {

    private static final Log log = LogFactory.getLog(DevDataInitializer.class);

    /** Monthly placeholder by plan rank (FCFA); annual = 10 months. Deliberately unrealistic round values. */
    private static final Map<Integer, Long> PLACEHOLDER_MONTHLY = Map.of(10, 1_000L, 20, 2_000L, 30, 3_000L);

    private final OrganizationRepository organisations;
    private final UserAccountRepository users;
    private final MembershipRepository memberships;
    private final OrganisationDefaults defaults;
    private final SubscriptionService subscriptions;
    private final PlanRepository plans;
    private final PasswordHasher passwords;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final String organisationName;
    private final String ownerEmail;
    private final String ownerPassword;

    public DevDataInitializer(OrganizationRepository organisations, UserAccountRepository users,
                              MembershipRepository memberships, OrganisationDefaults defaults, SubscriptionService subscriptions,
                              PlanRepository plans, PasswordHasher passwords, TransactionTemplate tx, Clock clock,
                              @Value("${fms.dev.organisation-name}") String organisationName,
                              @Value("${fms.dev.owner-email}") String ownerEmail,
                              @Value("${fms.dev.owner-password}") String ownerPassword) {
        this.organisations = organisations;
        this.users = users;
        this.memberships = memberships;
        this.defaults = defaults;
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.passwords = passwords;
        this.tx = tx;
        this.clock = clock;
        this.organisationName = organisationName;
        this.ownerEmail = ownerEmail;
        this.ownerPassword = ownerPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        String hash = passwords.hash(ownerPassword);
        tx.executeWithoutResult(status -> {
            Instant now = clock.instant();
            seedPlaceholderPrices();
            if (users.existsByEmail(ownerEmail)) {
                return;
            }
            OrganizationEntity org = organisations.findFirstByNameOrderByIdAsc(organisationName)
                    .orElseGet(() -> organisations.saveAndFlush(new OrganizationEntity(organisationName, now)));
            long userId = users.save(UserAccountEntity.verified(ownerEmail, "Propriétaire Démo", "+242 06 000 00 00",
                    hash, now)).getId();
            memberships.save(new MembershipEntity(userId, org.getId(), Role.OWNER, now));
            TenantContext.callAs(org.getId(), "system", () -> {
                defaults.seed(org.getId());
                SubscriberId subscriber = SubscriberId.of(org.getId());
                if (subscriptions.find(subscriber).isEmpty()) {
                    subscriptions.startTrial(subscriber, Actor.SYSTEM);
                }
                return null;
            });
            log.info("DEV: demo owner " + ownerEmail + " created in organisation " + org.getId());
        });
    }

    private void seedPlaceholderPrices() {
        for (Plan plan : plans.findAll()) {
            Long monthly = PLACEHOLDER_MONTHLY.get(plan.rank());
            if (!plan.prices().isEmpty() || monthly == null) {
                continue;
            }
            EnumMap<BillingCycle, Money> prices = new EnumMap<>(BillingCycle.class);
            prices.put(BillingCycle.MONTHLY, Money.of(monthly, "XAF"));
            prices.put(BillingCycle.ANNUAL, Money.of(monthly * 10, "XAF"));
            plans.save(new Plan(plan.code(), plan.name(), plan.description(), plan.active(), plan.trialEligible(),
                    plan.rank(), plan.features(), plan.limits(), prices));
            log.warn("DEV: placeholder prices set on plan " + plan.code() + " (not commercial prices)");
        }
    }
}
