package org.gu.fms.server.platform.security;

import org.gu.fms.server.account.Role;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/**
 * Who is calling, read from the verified access token. Never from the request body: a client cannot claim another
 * user or organisation.
 *
 * @param sessionId family of the refresh token this access token was issued from (one login on one device)
 */
public record AuthenticatedUser(long userId, long organisationId, Role role, UUID sessionId) {

    public static final String CLAIM_ORGANISATION = "org";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_SESSION = "sid";

    public static AuthenticatedUser of(Jwt jwt) {
        Object org = jwt.getClaims().get(CLAIM_ORGANISATION);
        if (!(org instanceof Number number)) {
            throw new IllegalStateException("Access token without organisation");
        }
        return new AuthenticatedUser(Long.parseLong(jwt.getSubject()), number.longValue(),
                Role.valueOf(jwt.getClaimAsString(CLAIM_ROLE)), UUID.fromString(jwt.getClaimAsString(CLAIM_SESSION)));
    }

    /** The caller of the current request; fails if the endpoint was reached without authentication. */
    public static AuthenticatedUser current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            return of(jwt);
        }
        throw new IllegalStateException("No authenticated user in the security context");
    }

    /** Actor written in the audit journal and the subscription history. */
    public String actor() {
        return "user:" + userId;
    }
}
