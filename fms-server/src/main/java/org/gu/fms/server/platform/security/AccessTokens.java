package org.gu.fms.server.platform.security;

import org.gu.fms.server.account.Role;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Short-lived access tokens (JWT, HS256, {@code fms.security.access-token-ttl}). The web keeps them in memory only;
 * the refresh cookie gets a new one. The role is copied at issue time, so a role change applies at the next refresh.
 */
@Component
public class AccessTokens {

    public static final String ISSUER = "fms";

    private final JwtEncoder encoder;
    private final SecurityProperties properties;

    public AccessTokens(JwtEncoder encoder, SecurityProperties properties) {
        this.encoder = encoder;
        this.properties = properties;
    }

    public record AccessToken(String value, Instant expiresAt) {
    }

    public AccessToken issue(long userId, long organisationId, Role role, UUID sessionId, Instant now) {
        Instant expiresAt = now.plus(properties.accessTokenTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(Long.toString(userId))
                .issuedAt(now)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim(AuthenticatedUser.CLAIM_ORGANISATION, organisationId)
                .claim(AuthenticatedUser.CLAIM_ROLE, role.name())
                .claim(AuthenticatedUser.CLAIM_SESSION, sessionId.toString())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(value, expiresAt);
    }
}
