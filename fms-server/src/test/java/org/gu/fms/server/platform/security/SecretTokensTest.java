package org.gu.fms.server.platform.security;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecretTokensTest {

    static SecurityProperties properties(String jwt, String token) {
        return new SecurityProperties(jwt, token, Duration.ofMinutes(15), Duration.ofDays(7), Duration.ofDays(30),
                Duration.ofSeconds(30), true, 4, Duration.ofHours(24), Duration.ofHours(1), Duration.ofMinutes(10),
                5, 4, Duration.ofSeconds(60));
    }

    static String key(char c) {
        return Base64.getEncoder().encodeToString(String.valueOf(c).repeat(48).getBytes());
    }

    private final SecretTokens tokens = new SecretTokens(properties(key('a'), key('b')));

    @Test
    void storedFormIsAKeyedHashNotTheSecret() {
        String token = tokens.newToken();
        String hash = tokens.hash(token);
        assertEquals(64, hash.length());
        assertFalse(hash.contains(token));
        assertTrue(tokens.matches(token, hash));
        assertFalse(tokens.matches(token + "x", hash));
        assertFalse(tokens.matches(null, hash));
        SecretTokens otherKey = new SecretTokens(properties(key('a'), key('c')));
        assertFalse(otherKey.matches(token, hash), "without the server key the hash cannot be reproduced");
    }

    @Test
    void codesHaveSixDigitsAndTokensAreUnique() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            String code = tokens.newCode();
            assertTrue(code.matches("\\d{6}"), code);
            assertTrue(seen.add(tokens.newToken()));
        }
    }

    @Test
    void typedCodesAreNormalised() {
        assertEquals("004217", SecretTokens.normalizeCode(" 004 217 "));
        assertNull(SecretTokens.normalizeCode("4217"));
        assertNull(SecretTokens.normalizeCode("12345a"));
        assertNull(SecretTokens.normalizeCode(null));
    }

    @Test
    void serverRefusesToStartWithoutRealSecrets() {
        assertThrows(IllegalStateException.class, () -> properties("", key('b')));
        assertThrows(IllegalStateException.class, () -> properties(Base64.getEncoder().encodeToString("short".getBytes()), key('b')));
        assertThrows(IllegalStateException.class, () -> properties(key('a'), key('a')));
        assertThrows(IllegalStateException.class, () -> properties("not base64 !", key('b')));
    }
}
