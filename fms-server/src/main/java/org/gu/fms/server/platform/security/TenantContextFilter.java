package org.gu.fms.server.platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.gu.fms.server.tenant.TenantContext;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Copies the organisation and the user of the verified access token into {@link TenantContext}, after the bearer
 * token filter. Not a Spring bean on purpose: it is placed in the security chain only (a bean would also be
 * registered a second time in the servlet chain).
 */
public class TenantContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain chain
    )
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        try {
            if (authentication != null && authentication.isAuthenticated()
                    && authentication.getPrincipal() instanceof Jwt jwt) {
                AuthenticatedUser user = AuthenticatedUser.of(jwt);
                TenantContext.set(user.organisationId(), user.actor());
            }
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
