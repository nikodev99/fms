package org.gu.fms.server.platform.mail;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * One e-mail of the outbox ({@code outbound_email}). The id is also the id of the JobRunr job that sends it, so
 * enqueuing it twice creates one job. The body may hold a link or a code: it is erased once the e-mail is sent or
 * abandoned, and never logged.
 */
@Entity
@Table(name = "outbound_email")
public class OutboundEmailEntity {

    public enum Status { PENDING, SENT, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 40, updatable = false)
    private String kind;

    @Column(nullable = false, length = 254, updatable = false)
    private String recipient;

    @Column(nullable = false, length = 200, updatable = false)
    private String subject;

    @Column(name = "body_text", columnDefinition = "text")
    private String bodyText;

    @Column(name = "body_html", columnDefinition = "text")
    private String bodyHtml;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Status status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OutboundEmailEntity() {
    }

    OutboundEmailEntity(EmailMessage message, Instant now) {
        this.kind = message.kind();
        this.recipient = message.recipient();
        this.subject = message.subject();
        this.bodyText = message.text();
        this.bodyHtml = message.html();
        this.status = Status.PENDING;
        this.createdAt = now;
    }

    /** @return the number of this attempt (1 for the first) */
    int startAttempt() {
        return ++attempts;
    }

    void markSent(Instant now) {
        status = Status.SENT;
        sentAt = now;
        lastError = null;
        eraseBody();
    }

    /** Records the error; on the last attempt the e-mail is abandoned and its body erased. */
    void recordFailure(String error, boolean abandon) {
        lastError = error == null ? null : error.length() > 500 ? error.substring(0, 500) : error;
        if (abandon) {
            status = Status.FAILED;
            eraseBody();
        }
    }

    private void eraseBody() {
        bodyText = null;
        bodyHtml = null;
    }

    /** The content to send, read while the row is locked. */
    EmailMessage toMessage() {
        return new EmailMessage(kind, recipient, subject, bodyText, bodyHtml);
    }

    String getBodyText() { return bodyText; }
    String getBodyHtml() { return bodyHtml; }

    public UUID getId() { return id; }
    public String getKind() { return kind; }
    public String getRecipient() { return recipient; }
    public Status getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getSentAt() { return sentAt; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }

    @Override
    public String toString() {
        return "OutboundEmailEntity[id=" + id + ", kind=" + kind + ", status=" + status + "]";
    }
}
