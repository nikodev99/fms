package org.gu.fms.server.platform.security;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Password hashing with Argon2id (OWASP parameters: 19 MiB, 2 iterations, 1 lane), stored with its id prefix
 * ({@code {argon2}...}) so the algorithm can be raised later and old hashes upgraded at the next login.
 * <p>
 * Each hash takes 19 MiB and tens of milliseconds of CPU. With virtual threads, nothing would stop hundreds of
 * simultaneous logins from exhausting the memory of the instance: a semaphore caps the hashes computed at the same
 * time ({@code fms.security.password-hash-concurrency}); requests beyond wait up to 10 s, then get 503.
 */
@Component
public class PasswordHasher {

    private static final String ID = "argon2";
    private static final long WAIT_SECONDS = 10;

    private final PasswordEncoder encoder;
    private final Semaphore permits;
    /** Verified when the e-mail is unknown, so an unknown address answers as slowly as a wrong password. */
    private final String dummyHash;

    public PasswordHasher(SecurityProperties properties) {
        Argon2PasswordEncoder argon2 = new Argon2PasswordEncoder(16, 32, 1, 19_456, 2);
        this.encoder = new DelegatingPasswordEncoder(ID, Map.of(ID, argon2));
        this.permits = new Semaphore(properties.passwordHashConcurrency(), true);
        this.dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    public String hash(String rawPassword) {
        return guarded(() -> encoder.encode(rawPassword));
    }

    public boolean matches(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null) {
            return false;
        }
        return guarded(() -> encoder.matches(rawPassword, storedHash));
    }

    /** Same cost as a real check, always false. */
    public void burnTime(String rawPassword) {
        guarded(() -> encoder.matches(rawPassword == null ? "" : rawPassword, dummyHash));
    }

    /** True when the stored hash uses older parameters and should be replaced after a successful login. */
    public boolean needsUpgrade(String storedHash) {
        return encoder.upgradeEncoding(storedHash);
    }

    private <T> T guarded(java.util.function.Supplier<T> work) {
        boolean acquired;
        try {
            acquired = permits.tryAcquire(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServerBusyException();
        }
        if (!acquired) {
            throw new ServerBusyException();
        }
        try {
            return work.get();
        } finally {
            permits.release();
        }
    }

    /** Too many password checks at once on this instance. Mapped to 503 {@code server_busy}. */
    public static class ServerBusyException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public ServerBusyException() {
            super("Too many password checks in progress");
        }
    }
}
