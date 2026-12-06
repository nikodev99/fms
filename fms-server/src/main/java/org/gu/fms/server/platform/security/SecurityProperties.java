package org.gu.fms.server.platform.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Base64;

/**
 * {@code fms.security.*} (values in application.yml; secrets from the environment in production).
 *
 * @param jwtSecret               base64, at least 32 bytes: signs the access tokens (HS256)
 * @param tokenSecret             base64, at least 32 bytes, different from jwtSecret: keys the HMAC under which
 *                                links, codes and refresh tokens are stored
 * @param accessTokenTtl          life of an access token (kept in browser memory only)
 * @param refreshTokenTtl         sliding life of a refresh token (cookie)
 * @param sessionMaxAge           absolute life of a login, whatever the refreshes
 * @param refreshReuseGrace       a rotated refresh token presented again within this delay is a race between two
 *                                tabs, not a theft
 * @param cookieSecure            Secure flag of the refresh cookie (false only for plain-http development)
 * @param passwordHashConcurrency password hashes computed at the same time (each Argon2 hash takes 19 MB)
 * @param signupLinkTtl           life of the e-mail verification link
 * @param passwordResetTtl        life of the password reset link
 * @param codeTtl                 life of a 6-digit code sent by e-mail
 * @param codeMaxAttempts         wrong entries allowed for one code
 * @param codeMaxSends            e-mails allowed for one code challenge (first send + resends)
 * @param resendDelay             minimum delay between two e-mails of the same kind to the same person
 */
@ConfigurationProperties("fms.security")
public record SecurityProperties(
        String jwtSecret,
        String tokenSecret,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        Duration sessionMaxAge,
        Duration refreshReuseGrace,
        boolean cookieSecure,
        int passwordHashConcurrency,
        Duration signupLinkTtl,
        Duration passwordResetTtl,
        Duration codeTtl,
        int codeMaxAttempts,
        int codeMaxSends,
        Duration resendDelay) {

    private static final int MIN_SECRET_BYTES = 32;

    public SecurityProperties {
        requireSecret("fms.security.jwt-secret (FMS_JWT_SECRET)", jwtSecret);
        requireSecret("fms.security.token-secret (FMS_TOKEN_SECRET)", tokenSecret);
        if (jwtSecret.equals(tokenSecret)) {
            throw new IllegalStateException("fms.security.jwt-secret and token-secret must be different");
        }
        if (refreshTokenTtl.compareTo(sessionMaxAge) > 0) {
            throw new IllegalStateException("fms.security.refresh-token-ttl must not exceed session-max-age");
        }
        if (passwordHashConcurrency < 1 || codeMaxAttempts < 1 || codeMaxSends < 1) {
            throw new IllegalStateException("fms.security: concurrency and code limits must be at least 1");
        }
    }

    public byte[] jwtKey() {
        return Base64.getDecoder().decode(jwtSecret);
    }

    public byte[] tokenKey() {
        return Base64.getDecoder().decode(tokenSecret);
    }

    /** Refuses to start without real secrets: a default key would let anyone forge a session. */
    private static void requireSecret(String name, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " is not set");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(name + " must be base64", e);
        }
        if (key.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(name + " must hold at least " + MIN_SECRET_BYTES + " bytes"
                    + " (generate one with: openssl rand -base64 48)");
        }
    }
}
