package org.gu.fms.server.account;

import org.gu.fms.server.platform.security.AccessTokens;
import org.gu.fms.server.platform.security.ClientInfo;
import org.gu.fms.server.platform.security.SecretTokens;
import org.gu.fms.server.platform.security.SecurityProperties;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Login sessions: a short access token (memory of the browser) and a rotated refresh token (HttpOnly cookie).
 * <p>
 * Rotation with reuse detection: each refresh revokes the presented token (ROTATED) and issues the next one and the
 * same family. If a ROTATED token comes back after {@code refresh-reuse-grace}, someone kept a copy: the whole
 * family is revoked (REUSE_DETECTED) and both the thief and the user must sign in again. Within the grace delay it
 * is two tabs refreshing at the same moment: refused with {@code refresh_race}, the tab retries with the new cookie.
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

    public Sessions(RefreshTokenRepository refreshTokens, SecretTokens tokens, AccessTokens accessTokens,
                    UserAccountRepository users, MembershipRepository memberships, SecurityEvents events,
                    SecurityProperties properties) {
        this.refreshTokens = refreshTokens;
        this.tokens = tokens;
        this.accessTokens = accessTokens;
        this.users = users;
        this.memberships = memberships;
        this.events = events;
        this.properties = properties;
    }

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
            if (token.getRevokeReason() == RefreshTokenEntity.RevokeReason.ROTATED) {
                if (token.getRevokedAt().isAfter(now.minus(properties.refreshReuseGrace()))) {
                    return new Refreshed.Rejected(AuthException.refreshRace());
                }
                int revoked = refreshTokens.revokeFamily(token.getFamilyId(), RefreshTokenEntity.RevokeReason.REUSE_DETECTED, now);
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
            refreshTokens.revokeFamily(token.getFamilyId(), RefreshTokenEntity.RevokeReason.USER_DISABLED, now);
            return new Refreshed.Rejected(AuthException.sessionInvalid());
        }
        token.revoke(RefreshTokenEntity.RevokeReason.ROTATED, now);
        if (!token.getFamilyExpiresAt().isAfter(now)) {
            return new Refreshed.Rejected(AuthException.sessionInvalid());
        }
        IssuedSession next = issue(membership.get(), token.getFamilyId(), token.getFamilyExpiresAt(), client, now);
        return new Refreshed.Ok(next, membership.get());
    }

    /** Logout of this device: the whole family, so an older copy of the cookie is dead too. */
    public Optional<Long> logout(String refreshToken, Instant now) {
        if (refreshToken == null) {
            return Optional.empty();
        }
        Optional<RefreshTokenEntity> token = refreshTokens.lockByTokenHash(tokens.hash(refreshToken));
        token.ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId(), RefreshTokenEntity.RevokeReason.LOGOUT, now));
        return token.map(RefreshTokenEntity::getUserId);
    }

    /** Every device of the user (password reset). */
    public int revokeAll(long userId, RefreshTokenEntity.RevokeReason reason, Instant now) {
        return refreshTokens.revokeAllOfUser(userId, reason, now);
    }

    /** Every device except the one making the request (a 2FA change keeps the current session). */
    public int revokeOthers(long userId, UUID keepFamily, RefreshTokenEntity.RevokeReason reason, Instant now) {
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
