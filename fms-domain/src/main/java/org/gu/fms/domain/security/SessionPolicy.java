package org.gu.fms.domain.security;

import org.gu.fms.domain.common.FieldError;

import java.time.Duration;
import java.util.List;

/**
 * Session rules of an organisation, set by its owner (Settings › Security): sign-out after a period without
 * activity, from 5 minutes to 1 hour, 30 minutes by default. A security rule: it applies to every member and never
 * depends on the subscription plan.
 *
 * @param idleTimeoutMinutes minutes without activity after which the session is closed
 */
public record SessionPolicy(int idleTimeoutMinutes) {

    public static final int MIN_IDLE_MINUTES = 5;
    public static final int MAX_IDLE_MINUTES = 60;
    public static final int DEFAULT_IDLE_MINUTES = 30;
    public static final SessionPolicy DEFAULT = new SessionPolicy(DEFAULT_IDLE_MINUTES);

    public List<FieldError> validate() {
        if (idleTimeoutMinutes < MIN_IDLE_MINUTES || idleTimeoutMinutes > MAX_IDLE_MINUTES) {
            return List.of(FieldError.of("idleTimeoutMinutes", "security.idleTimeout.range",
                    MIN_IDLE_MINUTES, MAX_IDLE_MINUTES));
        }
        return List.of();
    }

    public Duration idleTimeout() {
        return Duration.ofMinutes(idleTimeoutMinutes);
    }

    /** A stored value outside the range (edited by hand) falls back to the nearest limit, never to "no limit". */
    public static SessionPolicy clamped(int minutes) {
        return new SessionPolicy(Math.max(MIN_IDLE_MINUTES, Math.min(MAX_IDLE_MINUTES, minutes)));
    }
}
