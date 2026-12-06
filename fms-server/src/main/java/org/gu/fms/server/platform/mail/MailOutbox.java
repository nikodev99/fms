package org.gu.fms.server.platform.mail;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

/**
 * Transactional outbox of e-mails. {@link #enqueue} writes the e-mail in the transaction of the change that needs it
 * (a sign-up, a login code...), so a rolled-back change sends nothing and a committed one is never lost even if the
 * mail server is down. After commit, a JobRunr job sends it ({@link EmailDispatcher}); if the instance stops between
 * the commit and the creation of that job, {@code EmailDispatchJob} creates it a minute later.
 * <p>
 * Why not create the job inside the transaction: JobRunr writes its jobs with its own connection, outside this
 * transaction. A job created before the commit could run before the e-mail is visible, or after a rollback.
 */
@Component
public class MailOutbox {

    private final OutboundEmailRepository emails;
    private final EmailDispatcher dispatcher;
    private final Clock clock;

    public MailOutbox(OutboundEmailRepository emails, EmailDispatcher dispatcher, Clock clock) {
        this.emails = emails;
        this.dispatcher = dispatcher;
        this.clock = clock;
    }

    /** Must run inside a transaction: the e-mail exists only if the surrounding change commits. */
    public UUID enqueue(EmailMessage message) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("MailOutbox.enqueue requires an active transaction");
        }
        UUID id = emails.save(new OutboundEmailEntity(message, clock.instant())).getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                dispatcher.enqueueAfterCommit(id);
            }
        });
        return id;
    }

    /** True if an e-mail of this kind went to this address within {@code window} (anti-spam for public forms). */
    public boolean sentRecently(String recipient, String kind, Duration window) {
        return emails.existsByRecipientAndKindAndCreatedAtAfter(recipient, kind, clock.instant().minus(window));
    }
}
