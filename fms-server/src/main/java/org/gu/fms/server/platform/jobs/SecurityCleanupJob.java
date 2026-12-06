package org.gu.fms.server.platform.jobs;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.gu.fms.server.account.EmailCodeRepository;
import org.gu.fms.server.account.PasswordResetRepository;
import org.gu.fms.server.account.RefreshTokenRepository;
import org.gu.fms.server.account.SignupRequestRepository;
import org.gu.fms.server.platform.mail.OutboundEmailEntity.Status;
import org.gu.fms.server.platform.mail.OutboundEmailRepository;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Deletes what has no use any more: expired sign-ups, codes and reset links, dead refresh tokens, finished e-mails;
 * abandons e-mails still pending after a day (their body may hold a code or a link). Each kind is kept a while after
 * it expires so support can still explain a "link expired" message. The security trail ({@code security_event}) is
 * never deleted.
 */
@Component
public class SecurityCleanupJob {

    private static final Log log = LogFactory.getLog(SecurityCleanupJob.class);

    static final Duration KEEP_EXPIRED = Duration.ofDays(2);
    static final Duration KEEP_SESSIONS = Duration.ofDays(30);
    static final Duration KEEP_SENT_EMAILS = Duration.ofDays(30);
    static final Duration ABANDON_PENDING_EMAILS = Duration.ofDays(1);

    private final SignupRequestRepository signups;
    private final EmailCodeRepository codes;
    private final PasswordResetRepository resets;
    private final RefreshTokenRepository refreshTokens;
    private final OutboundEmailRepository emails;
    private final Clock clock;

    public SecurityCleanupJob(SignupRequestRepository signups, EmailCodeRepository codes,
                              PasswordResetRepository resets, RefreshTokenRepository refreshTokens,
                              OutboundEmailRepository emails, Clock clock) {
        this.signups = signups;
        this.codes = codes;
        this.resets = resets;
        this.refreshTokens = refreshTokens;
        this.emails = emails;
        this.clock = clock;
    }

    @Recurring(id = "security-cleanup", interval = "PT1H")
    @Job(name = "Security cleanup", retries = 0)
    public void run() {
        Instant now = clock.instant();
        int signupCount = signups.deleteExpiredBefore(now.minus(KEEP_EXPIRED));
        int codeCount = codes.deleteExpiredBefore(now.minus(KEEP_EXPIRED));
        int resetCount = resets.deleteExpiredBefore(now.minus(KEEP_EXPIRED));
        int tokenCount = refreshTokens.deleteDeadBefore(now.minus(KEEP_SESSIONS));
        int abandoned = emails.abandonPendingBefore(Status.PENDING, Status.FAILED, "Not sent within 24 hours",
                now.minus(ABANDON_PENDING_EMAILS));
        int emailCount = emails.deleteFinishedBefore(List.of(Status.SENT, Status.FAILED), now.minus(KEEP_SENT_EMAILS));
        if (abandoned > 0) {
            log.warn("Cleanup: " + abandoned + " e-mail(s) still pending after 24 hours abandoned");
        }
        if (signupCount + codeCount + resetCount + tokenCount + emailCount > 0) {
            log.info("Cleanup: " + signupCount + " sign-up(s), " + codeCount + " code(s), " + resetCount
                    + " reset link(s), " + tokenCount + " refresh token(s), " + emailCount + " e-mail(s)");
        }
    }
}
