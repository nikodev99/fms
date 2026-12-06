package org.gu.fms.server.account;

import org.gu.fms.server.platform.security.SecretTokens;
import org.gu.fms.server.platform.security.SecurityProperties;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Six-digit codes sent by e-mail ({@link EmailCodeEntity}): second step of the login, and proof that the address
 * receives mail before 2FA is switched on. A code is single-use, expires after {@code fms.security.code-ttl},
 * dies after {@code code-max-attempts} wrong entries, and can be re-sent {@code code-max-sends - 1} times, no more
 * often than {@code resend-delay}. Issuing a new code closes the previous open one of the same purpose.
 * <p>
 * Every method must run inside a transaction (the code is locked with SELECT ... FOR UPDATE).
 */
@Component
public class EmailCodes {

    public enum Purpose { LOGIN, ENABLE_2FA }

    /** The code in clear goes into the e-mail only. */
    public record Issued(UUID id, long userId, String code, Instant expiresAt, Instant resendAt) {
        @Override
        public String toString() {
            return "Issued[id=" + id + ", userId=" + userId + "]";
        }
    }

    public sealed interface Check {
        record Valid(long userId) implements Check {
        }

        record Wrong(long userId, int attemptsLeft) implements Check {
        }

        record Unusable() implements Check {
        }
    }

    private final EmailCodeRepository codes;
    private final SecretTokens tokens;
    private final SecurityProperties properties;

    public EmailCodes(EmailCodeRepository codes, SecretTokens tokens, SecurityProperties properties) {
        this.codes = codes;
        this.tokens = tokens;
        this.properties = properties;
    }

    public Issued issue(long userId, Purpose purpose, Instant now) {
        codes.closeOpenCodes(userId, purpose, now);
        String code = tokens.newCode();
        Instant expiresAt = now.plus(properties.codeTtl());
        EmailCodeEntity saved = codes.save(new EmailCodeEntity(userId, purpose, tokens.hash(code), expiresAt, now));
        return new Issued(saved.getId(), userId, code, expiresAt, now.plus(properties.resendDelay()));
    }

    /**
     * Checks a submitted code. A wrong code is counted (the caller must commit before reporting the refusal); the last
     * allowed wrong entry closes the code.
     *
     * @param submitted six digits, or null if what was typed is not a code (counted as wrong)
     */
    public Check check(UUID id, Purpose purpose, String submitted, Instant now) {
        Optional<EmailCodeEntity> found = lock(id, purpose);
        if (found.isEmpty() || !found.get().isUsable(now, properties.codeMaxAttempts())) {
            return new Check.Unusable();
        }
        EmailCodeEntity code = found.get();
        if (submitted != null && tokens.matches(submitted, code.getCodeHash())) {
            code.consume(now);
            return new Check.Valid(code.getUserId());
        }
        int left = code.recordWrongAttempt(now, properties.codeMaxAttempts());
        return new Check.Wrong(code.getUserId(), left);
    }

    /** New code for the same challenge, or a refusal (expired, too soon, too many e-mails). */
    public Issued resend(UUID id, Purpose purpose, Instant now) {
        EmailCodeEntity row = lock(id, purpose).filter(c -> c.isUsable(now, properties.codeMaxAttempts()))
                .orElseThrow(AuthException::codeExpired);
        Instant allowedAt = row.getLastSentAt().plus(properties.resendDelay());
        if (allowedAt.isAfter(now)) {
            throw AuthException.tooSoon(allowedAt, now);
        }
        if (row.getSends() >= properties.codeMaxSends()) {
            throw AuthException.tooManyCodes();
        }
        String code = tokens.newCode();
        Instant expiresAt = now.plus(properties.codeTtl());
        row.resend(tokens.hash(code), expiresAt, now);
        return new Issued(id, row.getUserId(), code, expiresAt, now.plus(properties.resendDelay()));
    }

    private Optional<EmailCodeEntity> lock(UUID id, Purpose purpose) {
        return id == null ? Optional.empty() : codes.lockByIdAndPurpose(id, purpose);
    }
}
