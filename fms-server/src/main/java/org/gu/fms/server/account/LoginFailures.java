package org.gu.fms.server.account;

import org.gu.fms.domain.security.UserRules;
import org.gu.fms.server.platform.security.ClientInfo;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Wrong password or wrong code: counted on the locked user row, and the account is locked with the same rule as the
 * desktop ({@link UserRules#lockFor}: from the 5th failure, 1 minute, doubled each time, 30 minutes at most). A
 * successful login resets the counter. Must run in a transaction that is committed even though the request is
 * refused.
 */
@Component
public class LoginFailures {

    private final SecurityEvents events;

    public LoginFailures(SecurityEvents events) {
        this.events = events;
    }

    /**
     * @param user loaded with {@link UserAccountRepository#lockById} in the current transaction
     * @return the end of the lock this failure caused, or null if the account is not locked
     */
    public Instant record(UserAccountEntity user, Long organisationId, String event, ClientInfo client, Instant now) {
        int failures = user.recordFailedLogin(now);
        events.record(user.getId(), organisationId, event, client, Map.of("failedLogins", failures));
        Duration lock = UserRules.lockFor(failures);
        if (lock.isZero()) {
            return null;
        }
        Instant until = now.plus(lock);
        user.lockUntil(until);
        events.record(user.getId(), organisationId, SecurityEvents.ACCOUNT_LOCKED, client,
                Map.of("failedLogins", failures, "minutes", lock.toMinutes()));
        return until;
    }
}
