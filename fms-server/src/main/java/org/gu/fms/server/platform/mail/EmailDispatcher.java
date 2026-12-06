package org.gu.fms.server.platform.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.scheduling.JobScheduler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.UUID;

/**
 * Sends the e-mails of the outbox, one JobRunr job per e-mail, with the e-mail id as job id: creating the job twice
 * (after commit, then by the {@code EmailDispatchJob} catch-up) creates it once. JobRunr runs a job on one instance
 * at a time and retries it after a failure ({@link #RETRIES} times, delays from
 * {@code jobrunr.jobs.retry-back-off-time-seed}: 8 s, 64 s, ~8.5 min, ~68 min).
 * <p>
 * Each attempt is counted on the row; the last failed attempt marks the e-mail FAILED and erases its body.
 * Delivery is "at least once": an instance that stops after the SMTP server accepted the e-mail but before the row
 * is marked SENT lets JobRunr run the job again.
 */
@Component
public class EmailDispatcher {

    private static final Log log = LogFactory.getLog(EmailDispatcher.class);

    /** Retries after the first attempt. Must stay a constant: it is read by the {@code @Job} annotation. */
    static final int RETRIES = 4;
    static final int MAX_ATTEMPTS = RETRIES + 1;

    private final OutboundEmailRepository emails;
    private final JobScheduler jobs;
    private final JavaMailSender mailSender;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final String from;

    public EmailDispatcher(OutboundEmailRepository emails, JobScheduler jobs, JavaMailSender mailSender,
                           TransactionTemplate tx, Clock clock, @Value("${fms.mail.from}") String from) {
        this.emails = emails;
        this.jobs = jobs;
        this.mailSender = mailSender;
        this.tx = tx;
        this.clock = clock;
        this.from = from;
    }

    /**
     * Creates the sending job of a committed e-mail. Never throws: if JobRunr's tables cannot be reached now, the
     * e-mail stays PENDING and {@code EmailDispatchJob} creates the job later.
     */
    public void enqueueAfterCommit(UUID emailId) {
        try {
            enqueue(emailId);
        } catch (RuntimeException e) {
            log.warn("Job for e-mail " + emailId + " not created; the outbox catch-up will create it", e);
        }
    }

    /** Idempotent: a job with this id that already exists is kept as it is. */
    public void enqueue(UUID emailId) {
        jobs.<EmailDispatcher>enqueue(emailId, dispatcher -> dispatcher.send(emailId));
    }

    /** The job. Public because JobRunr calls it on the Spring bean. */
    @Job(name = "E-mail %0", retries = RETRIES)
    public void send(UUID emailId) throws MessagingException {
        Attempt attempt = tx.execute(status -> emails.lockById(emailId)
                .filter(e -> e.getStatus() == OutboundEmailEntity.Status.PENDING)
                .map(e -> new Attempt(e.startAttempt(), e.toMessage()))
                .orElse(null));
        if (attempt == null) {
            return;                                  // already sent, abandoned or cleaned up: nothing to do
        }
        try {
            deliver(attempt.message());
        } catch (MessagingException | RuntimeException e) {   // MailException is a RuntimeException
            boolean abandon = attempt.number() >= MAX_ATTEMPTS;
            tx.executeWithoutResult(status -> emails.lockById(emailId)
                    .ifPresent(row -> row.recordFailure(String.valueOf(e.getMessage()), abandon)));
            if (abandon) {
                log.error("E-mail " + emailId + " to " + attempt.message().recipient() + " abandoned after "
                        + attempt.number() + " attempts", e);
            } else {
                log.warn("E-mail " + emailId + " attempt " + attempt.number() + " failed: " + e.getMessage());
            }
            throw e;                                 // JobRunr records the failure and schedules the retry
        }
        tx.executeWithoutResult(status -> emails.lockById(emailId).ifPresent(row -> row.markSent(clock.instant())));
        log.debug("E-mail " + emailId + " sent to " + attempt.message().recipient());
    }

    private void deliver(EmailMessage email) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, email.html() != null, "UTF-8");
        helper.setFrom(from);
        helper.setTo(email.recipient());
        helper.setSubject(email.subject());
        if (email.html() != null) {
            helper.setText(email.text(), email.html());
        } else {
            helper.setText(email.text());
        }
        mailSender.send(message);
    }

    private record Attempt(int number, EmailMessage message) {
    }
}
