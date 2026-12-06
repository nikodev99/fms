package org.gu.fms.server.platform.jobs;

import com.globalunderscore.subscription.core.service.SubscriptionService;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;
import org.springframework.stereotype.Component;

/**
 * Persists the time-based subscription transitions (trial over, grace over...) and their events. Replaces the
 * library's own timer ({@code gu.subscription.maintenance.enabled: false}) so every background job of FMS is
 * scheduled, run on one instance and visible in one place (JobRunr). Access decisions never wait for it:
 * gu-subscription computes the status from the dates on every check.
 */
@Component
public class SubscriptionMaintenanceJob {

    private static final Log log = LogFactory.getLog(SubscriptionMaintenanceJob.class);
    static final int BATCH = 500;

    private final SubscriptionService subscriptions;

    public SubscriptionMaintenanceJob(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Recurring(id = "subscription-maintenance", interval = "PT15M")
    @Job(name = "Subscription maintenance", retries = 0)
    public void run() {
        int changed = subscriptions.processStatusTransitions(BATCH);
        if (changed > 0) {
            log.info("Subscription maintenance: " + changed + " subscription(s) changed status");
        }
    }
}
