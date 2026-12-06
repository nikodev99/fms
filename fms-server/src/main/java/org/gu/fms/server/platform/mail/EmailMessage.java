package org.gu.fms.server.platform.mail;

/**
 * One e-mail to send. {@code kind} is stable (rate limits, statistics); the text is already in the recipient's
 * language. {@code html} is optional, {@code text} is always sent as the plain alternative.
 */
public record EmailMessage(String kind, String recipient, String subject, String text, String html) {

    public EmailMessage {
        if (kind == null || recipient == null || subject == null || text == null) {
            throw new IllegalArgumentException("kind, recipient, subject and text are required");
        }
    }

    /** The body may hold a code or a link: never logged. */
    @Override
    public String toString() {
        return "EmailMessage[kind=" + kind + ", recipient=" + recipient + ", subject=" + subject + "]";
    }
}
