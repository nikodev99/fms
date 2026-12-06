package org.gu.fms.server.platform.mail;

import org.jobrunr.jobs.annotations.Job;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class OutboundEmailEntityTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

    private static OutboundEmailEntity email() {
        return new OutboundEmailEntity(new EmailMessage("LOGIN_CODE", "a@exemple.cg", "Code", "123456", "<p>123456</p>"),
                NOW);
    }

    @Test
    void sendingErasesTheBody() {
        OutboundEmailEntity e = email();
        assertEquals(1, e.startAttempt());
        e.markSent(NOW);
        assertEquals(OutboundEmailEntity.Status.SENT, e.getStatus());
        assertNull(e.getBodyText());
        assertNull(e.getBodyHtml());
    }

    @Test
    void failuresKeepTheBodyUntilTheEmailIsAbandoned() {
        OutboundEmailEntity e = email();
        e.startAttempt();
        e.recordFailure("x".repeat(600), false);
        assertEquals(OutboundEmailEntity.Status.PENDING, e.getStatus());
        assertEquals(500, e.getLastError().length());
        assertEquals("123456", e.getBodyText());
        e.recordFailure("timeout", true);
        assertEquals(OutboundEmailEntity.Status.FAILED, e.getStatus());
        assertNull(e.getBodyText());
    }

    @Test
    void attemptsOfTheRowMatchTheJobRetries() throws Exception {
        Job job = EmailDispatcher.class.getMethod("send", UUID.class).getAnnotation(Job.class);
        assertEquals(EmailDispatcher.MAX_ATTEMPTS, job.retries() + 1);
    }
}
