package org.gu.fms.server.account;

/**
 * Result of a transaction that must commit even when the request is refused (a wrong code is counted, a stolen
 * session is revoked): the transaction returns the refusal instead of throwing it, and the caller throws it
 * <em>after</em> the commit. Throwing inside would roll the counter back.
 */
record Outcome<T>(T value, AuthException refusal) {

    static <T> Outcome<T> ok(T value) {
        return new Outcome<>(value, null);
    }

    static <T> Outcome<T> refused(AuthException refusal) {
        return new Outcome<>(null, refusal);
    }

    T orThrow() {
        if (refusal != null) {
            throw refusal;
        }
        return value;
    }
}
