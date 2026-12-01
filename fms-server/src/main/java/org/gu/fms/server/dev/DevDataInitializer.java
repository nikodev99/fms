package org.gu.fms.server.dev;

import com.globalunderscore.subscription.core.model.Actor;
import com.globalunderscore.subscription.core.model.SubscriberId;
import com.globalunderscore.subscription.core.service.SubscriptionService;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationRepository;
import org.gu.fms.server.tenant.TenantContext;
import org.gu.fms.server.vehicle.VehicleCategoryService;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

/**
 * DEV ONLY: stands in for the future sign-up flow. Creates the demo organisation once, with the default vehicle
 * categories and a 15-day Standard trial, exactly what registration will do.
 */
@Component
@Profile("dev")
public class DevDataInitializer implements ApplicationRunner {

    private static final Log log = LogFactory.getLog(DevDataInitializer.class);

    private final OrganizationRepository organisations;
    private final VehicleCategoryService categories;
    private final SubscriptionService subscriptions;
    private final DevOrganisation devOrganisation;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final String organisationName;

    public DevDataInitializer(OrganizationRepository organisations, VehicleCategoryService categories,
                              SubscriptionService subscriptions, DevOrganisation devOrganisation,
                              TransactionTemplate tx, Clock clock,
                              @Value("${fms.dev.organisation-name}") String organisationName) {
        this.organisations = organisations;
        this.categories = categories;
        this.subscriptions = subscriptions;
        this.devOrganisation = devOrganisation;
        this.tx = tx;
        this.clock = clock;
        this.organisationName = organisationName;
    }

    @Override
    public void run(@NonNull ApplicationArguments args) {
        Long id = tx.execute(status -> {
            OrganizationEntity org = organisations.findFirstByNameOrderByIdAsc(organisationName)
                    .orElseGet(() -> organisations.save(new OrganizationEntity(organisationName, clock.instant())));
            TenantContext.set(org.getId(), "system");
            try {
                categories.seedDefaultsIfEmpty(org.getId());
                SubscriberId subscriber = SubscriberId.of(org.getId());
                if (subscriptions.find(subscriber).isEmpty()) {
                    subscriptions.startTrial(subscriber, Actor.SYSTEM);
                }
            } finally {
                TenantContext.clear();
            }
            return org.getId();
        });
        devOrganisation.set(id);
        log.info("DEV: requests are attached to organisation " + id + " (\"" + organisationName + "\")");
    }
}
