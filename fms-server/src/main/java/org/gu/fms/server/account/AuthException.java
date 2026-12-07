package org.gu.fms.server.account;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Refusal of a sign-in operation, sent as RFC 9457 with a stable {@code code} (ApiProblemHandler). The messages
 * are deliberately vague where precision would help an attacker (an unknown e-mail and a wrong password give the
 * same {@code invalid_credentials}).
 */
public class AuthException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final String code;
    private final transient Map<String, Object> properties;

    public AuthException(int status, String code, String detail, Map<String, Object> properties) {
        super(detail);
        this.status = status;
        this.code = code;
        this.properties = properties == null ? Map.of() : Map.copyOf(properties);
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public Map<String, Object> properties() {
        return properties;
    }

    // ------------------------------------------------------------------ the refusals

    public static AuthException invalidCredentials() {
        return new AuthException(401, "invalid_credentials", "E-mail or password incorrect", null);
    }

    public static AuthException emailNotVerified() {
        return new AuthException(403, "email_not_verified", "Confirm your e-mail address first", null);
    }

    public static AuthException accountDisabled() {
        return new AuthException(403, "account_disabled", "This account is disabled", null);
    }

    public static AuthException locked(Instant until, Instant now) {
        return new AuthException(423, "account_locked", "Too many failed attempts",
                Map.of("retryAfterSeconds", seconds(until, now)));
    }

    public static AuthException codeInvalid(int attemptsLeft) {
        return new AuthException(400, "code_invalid", "Wrong code", Map.of("attemptsLeft", attemptsLeft));
    }

    public static AuthException codeExpired() {
        return new AuthException(410, "code_expired", "This code can no longer be used", null);
    }

    public static AuthException tooSoon(Instant allowedAt, Instant now) {
        return new AuthException(429, "too_soon", "Wait before asking for another e-mail",
                Map.of("retryAfterSeconds", seconds(allowedAt, now)));
    }

    public static AuthException tooManyCodes() {
        return new AuthException(429, "too_many_codes", "Too many codes sent: sign in again", null);
    }

    public static AuthException tokenInvalid() {
        return new AuthException(400, "token_invalid", "This link is invalid or was already used", null);
    }

    public static AuthException tokenExpired() {
        return new AuthException(410, "token_expired", "This link has expired", null);
    }

    public static AuthException sessionInvalid() {
        return new AuthException(401, "session_invalid", "Sign in again", null);
    }

    /** No activity for longer than the organisation's delay (Settings › Security): the session was closed. */
    public static AuthException sessionIdle() {
        return new AuthException(401, "session_idle_timeout", "Signed out after a period without activity", null);
    }

    /** A rotated refresh token reused within the grace delay: two tabs refreshed together, not a theft. */
    public static AuthException refreshRace() {
        return new AuthException(401, "refresh_race", "Session refreshed by another tab", null);
    }

    public static AuthException missingClientHeader() {
        return new AuthException(403, "client_header_required", "Missing X-Requested-With header", null);
    }

    private static long seconds(Instant until, Instant now) {
        return Math.max(1, Duration.between(now, until).toSeconds() + 1);
    }
}
