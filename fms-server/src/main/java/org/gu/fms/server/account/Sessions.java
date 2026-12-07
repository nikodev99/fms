package org.gu.fms.server.account;

import org.gu.fms.server.platform.security.AccessTokens;
import org.gu.fms.server.platform.security.ClientInfo;
import org.gu.fms.server.platform.security.SecretTokens;
import org.gu.fms.server.platform.security.SecurityProperties;
import org.gu.fms.server.account.RefreshTokenEntity.RevokeReason;
import org.gu.fms.server.settings.SecurityPolicyService;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Login sessions: a short access token (memory of the browser) and a rotated refresh token (HttpOnly cookie).
 * <p>
 * Rotation with reuse detection: each refresh revokes the presented token (ROTATED) and issues the next one in the
 * same family. If a ROTATED token comes back after {@code refresh-reuse-grace}, someone kept a copy: the whole
 * family is revoked (REUSE_DETECTED) and both the thief and the user must sign in again. Within the grace delay it
 * is two tabs refreshing at the same moment: refused with {@code refresh_race}, the tab retries with the new cookie.
 * <p>
 * Inactivity (ADR SaaS-004): a refresh is refused ({@code session_idle_timeout}, family revoked IDLE_TIMEOUT) once
 * the session has had no activity for longer than the organisation's delay (Settings › Security). The browser signs
 * out by itself at that moment; this check is the server's backstop for a tab left open, asleep or tampered with.
 * <p>
 * Every method runs inside the caller's transaction.
 */
@Component
public class Sessions {

    public record IssuedSession(UUID familyId, String accessToken, Instant accessExpiresAt, String refreshToken,
                                Instant refreshExpiresAt) {
        @Override
        public String toString() {
            return "IssuedSession[familyId=" + familyId + "]";
        }
    }

    public sealed interface Refreshed {
        record Ok(IssuedSession session, MembershipEntity membership) implements Refreshed {
        }

        record Rejected(AuthException reason) implements Refreshed {
        }
    }

    private final RefreshTokenRepository refreshTokens;
    private final SecretTokens tokens;
    private final AccessTokens accessTokens;
    private final UserAccountRepository users;
    private final MembershipRepository memberships;
    private final SecurityEvents events;
    private final SecurityProperties properties;
    private final SecurityPolicyService policies;

    public Sessions(RefreshTokenRepository refreshTokens, SecretTokens tokens, AccessTokens accessTokens,
                    UserAccountRepository users, MembershipRepository memberships, SecurityEvents events,
                    SecurityProperties properties, SecurityPolicyService policies) {
        this.refreshTokens = refreshTokens;
        this.tokens = tokens;
        this.accessTokens = accessTokens;
        this.users = users;
        this.memberships = memberships;
        this.events = events;
        this.properties = properties;
        this.policies = policies;
    }

    /** Margin on the inactivity delay: activity is reported at most once a minute. */
    static final Duration IDLE_GRACE = Duration.ofMinutes(2);

    /** New login on a device: new family. */
    public IssuedSession start(MembershipEntity membership, ClientInfo client, Instant now) {
        UUID familyId = UUID.randomUUID();
        Instant familyExpiresAt = now.plus(properties.sessionMaxAge());
        return issue(membership, familyId, familyExpiresAt, client, now);
    }

    public Refreshed refresh(String refreshToken, ClientInfo client, Instant now) {
        Optional<RefreshTokenEntity> found = refreshToken == null ? Optional.empty()
                : refreshTokens.lockByTokenHash(tokens.hash(refreshToken));
        if (found.isEmpty()) {
            return new Refreshed.Rejected(AuthException.sessionInvalid());
        }
        RefreshTokenEntity token = found.get();
        if (token.getRevokedAt() != null) {
            if (token.getRevokeReason() == RevokeReason.ROTATED) {
                if (token.getRevokedAt().isAfter(now.minus(properties.refreshReuseGrace()))) {
                    return new Refreshed.Rejected(AuthException.refreshRace());
                }
                int revoked = refreshTokens.revokeFamily(token.getFamilyId(), RevokeReason.REUSE_DETECTED, now);
                events.record(token.getUserId(), null, SecurityEvents.SESSION_REUSE_DETECTED, client,
                        Map.of("family", token.getFamilyId().toString(), "revoked", revoked));
            }
            return new Refreshed.Rejected(AuthException.sessionInvalid());
        }
        if (!token.getExpiresAt().isAfter(now)) {
            return new Refreshed.Rejected(AuthException.sessionInvalid());
        }
        Optional<UserAccountEntity> user = users.findById(token.getUserId());
        Optional<MembershipEntity> membership = memberships.findByUserId(token.getUserId());
        if (user.isEmpty() || !user.get().isActive() || membership.isEmpty()) {
            refreshTokens.revokeFamily(token.getFamilyId(), RevokeReason.USER_DISABLED, now);
            return new Refreshed.Rejected(AuthException.sessionInvalid());
        }
        if (idle(token, membership.get(), now)) {
            refreshTokens.revokeFamily(token.getFamilyId(), RevokeReason.IDLE_TIMEOUT, now);
            events.record(token.getUserId(), membership.get().getOrganisationId(), SecurityEvents.SESSION_IDLE_TIMEOUT,
                    client, Map.of("family", token.getFamilyId().toString()));
            return new Refreshed.Rejected(AuthException.sessionIdle());
        }
        token.revoke(RevokeReason.ROTATED, now);
        if (!token.getFamilyExpiresAt().isAfter(now)) {
            return new Refreshed.Rejected(AuthException.sessionInvalid());
        }
        IssuedSession next = issue(membership.get(), token.getFamilyId(), token.getFamilyExpiresAt(), client, now);
        return new Refreshed.Ok(next, membership.get());
    }

    /** Answer to an activity report. */
    public enum Activity { RECORDED, IDLE, DEAD }

    /**
     * The browser reports that the user is working (at most once a minute). A token rotated a moment ago by another
     * tab is ignored, not refused: the next report carries the new cookie.
     *
     * @return DEAD if the session is revoked or expired; IDLE (family revoked IDLE_TIMEOUT) if it had no activity for
     *         longer than the delay: the browser signs out in both cases
     */
    public Activity recordActivity(String refreshToken, ClientInfo client, Instant now) {
        Optional<RefreshTokenEntity> found = refreshToken == null ? Optional.empty()
                : refreshTokens.lockByTokenHash(tokens.hash(refreshToken));
        if (found.isEmpty()) {
            return Activity.DEAD;
        }
        RefreshTokenEntity token = found.get();
        if (token.getRevokedAt() != null) {
            boolean justRotated = token.getRevokeReason() == RevokeReason.ROTATED
                    && token.getRevokedAt().isAfter(now.minus(properties.refreshReuseGrace()));
            return justRotated ? Activity.RECORDED : Activity.DEAD;
        }
        if (!token.getExpiresAt().isAfter(now)) {
            return Activity.DEAD;
        }
        Optional<MembershipEntity> membership = memberships.findByUserId(token.getUserId());
        if (membership.isEmpty()) {
            return Activity.DEAD;
        }
        if (idle(token, membership.get(), now)) {
            refreshTokens.revokeFamily(token.getFamilyId(), RevokeReason.IDLE_TIMEOUT, now);
            events.record(token.getUserId(), membership.get().getOrganisationId(), SecurityEvents.SESSION_IDLE_TIMEOUT,
                    client, Map.of("family", token.getFamilyId().toString()));
            return Activity.IDLE;
        }
        token.recordActivity(now);
        return Activity.RECORDED;
    }

    /**
     * Idle longer than the organisation's delay, measured from the latest proof of activity (report or refresh).
     * {@link #IDLE_GRACE} covers the browser's once-a-minute reporting and clock differences.
     */
    private boolean idle(RefreshTokenEntity token, MembershipEntity membership, Instant now) {
        Duration limit = policies.policyOf(membership.getOrganisationId()).idleTimeout().plus(IDLE_GRACE);
        return token.lastActivity().plus(limit).isBefore(now);
    }

    /** Logout of this device: the whole family, so an older copy of the cookie is dead too. */
    public Optional<Long> logout(String refreshToken, Instant now) {
        if (refreshToken == null) {
            return Optional.empty();
        }
        Optional<RefreshTokenEntity> token = refreshTokens.lockByTokenHash(tokens.hash(refreshToken));
        token.ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId(), RevokeReason.LOGOUT, now));
        return token.map(RefreshTokenEntity::getUserId);
    }

    /** Every device of the user (password reset). */
    public int revokeAll(long userId, RevokeReason reason, Instant now) {
        return refreshTokens.revokeAllOfUser(userId, reason, now);
    }

    /** Every device except the one making the request (a 2FA change keeps the current session). */
    public int revokeOthers(long userId, UUID keepFamily, RevokeReason reason, Instant now) {
        return refreshTokens.revokeOthersOfUser(userId, keepFamily, reason, now);
    }

    // ------------------------------------------------------------------ internals

    private IssuedSession issue(MembershipEntity membership, UUID familyId, Instant familyExpiresAt,
                                ClientInfo client, Instant now) {
        String refresh = tokens.newToken();
        Instant sliding = now.plus(properties.refreshTokenTtl());
        Instant refreshExpiresAt = sliding.isBefore(familyExpiresAt) ? sliding : familyExpiresAt;
        refreshTokens.save(new RefreshTokenEntity(membership.getUserId(), familyId, tokens.hash(refresh),
                refreshExpiresAt, familyExpiresAt, client.userAgent(), client.ipAddress(), now));
        AccessTokens.AccessToken access = accessTokens.issue(membership.getUserId(), membership.getOrganisationId(),
                membership.getRole(), familyId, now);
        return new IssuedSession(familyId, access.value(), access.expiresAt(), refresh, refreshExpiresAt);
    }
}
