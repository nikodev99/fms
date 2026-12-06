package org.gu.fms.server.platform.jobs;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.gu.fms.server.platform.mail.EmailDispatcher;
import org.gu.fms.server.platform.mail.OutboundEmailEntity;
import org.gu.fms.server.platform.mail.OutboundEmailRepository;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Catch-up of the outbox: creates the sending job of e-mails that have none, because the instance stopped between
 * the commit and the creation of the job, or JobRunr's tables could not be reached at that moment. Only e-mails
 * never attempted and older than {@link #GRACE} are taken (the normal path creates the job within milliseconds);
 * creating a job that already exists does nothing, since the job id is the e-mail id.
 */
@Component
public class EmailDispatchJob {

    private static final Log log = LogFactory.getLog(EmailDispatchJob.class);

    static final Duration GRACE = Duration.ofMinutes(1);
    /** Older pending e-mails are abandoned by {@link SecurityCleanupJob}. */
    static final Duration WINDOW = Duration.ofDays(1);
    static final int BATCH = 200;

    private final OutboundEmailRepository emails;
    private final EmailDispatcher dispatcher;
    private final Clock clock;

    public EmailDispatchJob(OutboundEmailRepository emails, EmailDispatcher dispatcher, Clock clock) {
        this.emails = emails;
        this.dispatcher = dispatcher;
        this.clock = clock;
    }

    @Recurring(id = "email-outbox-catch-up", interval = "PT1M")
    @Job(name = "Outbox e-mails: create missing jobs", retries = 0)
    public void run() {
        Instant now = clock.instant();
        List<UUID> ids = emails.findIdsNotAttempted(OutboundEmailEntity.Status.PENDING, now.minus(WINDOW), now.minus(GRACE),
                PageRequest.of(0, BATCH));
        ids.forEach(dispatcher::enqueue);
        if (!ids.isEmpty()) {
            log.info("Outbox catch-up: job created for " + ids.size() + " e-mail(s)");
        }
    }
}
