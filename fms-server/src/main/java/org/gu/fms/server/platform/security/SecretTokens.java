package org.gu.fms.server.platform.security;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Random secrets handed to users (e-mail links, 6-digit codes, refresh tokens) and the only form under which they
 * are stored: an HMAC-SHA256 keyed with {@code fms.security.token-secret}. A leaked database alone cannot be used to
 * log in, open a link, or brute-force a 6-digit code offline.
 */
@Component
public class SecretTokens {

    private static final String ALGORITHM = "HmacSHA256";
    private static final int TOKEN_BYTES = 32;
    private static final int CODE_DIGITS = 6;
    private static final int CODE_BOUND = 1_000_000;

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    public SecretTokens(SecurityProperties properties) {
        this.key = new SecretKeySpec(properties.tokenKey(), ALGORITHM);
    }

    /** 256 random bits, URL-safe (e-mail links, refresh cookie). */
    public String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Six digits, leading zeros kept ("004217"). */
    public String newCode() {
        return String.format("%0" + CODE_DIGITS + "d", random.nextInt(CODE_BOUND));
    }

    /** Stored form: 64 lower-case hex characters. */
    public String hash(String secret) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(secret.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }

    /** Constant-time comparison of a submitted secret with a stored hash. */
    public boolean matches(String submitted, String storedHash) {
        if (submitted == null || storedHash == null) {
            return false;
        }
        return MessageDigest.isEqual(hash(submitted).getBytes(StandardCharsets.US_ASCII),
                storedHash.getBytes(StandardCharsets.US_ASCII));
    }

    /** A code as typed by a person: spaces removed, exactly six digits, or null. */
    public static String normalizeCode(String raw) {
        if (raw == null) {
            return null;
        }
        String digits = raw.replaceAll("\\s", "");
        return digits.matches("\\d{" + CODE_DIGITS + "}") ? digits : null;
    }
}
