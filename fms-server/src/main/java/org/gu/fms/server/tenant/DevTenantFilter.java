package org.gu.fms.server.tenant;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.gu.fms.server.dev.DevOrganisation;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * DEV ONLY: attaches every request to the demo organisation, or to the one named in the
 * {@code X-Organisation-Id} header (to test tenant isolation by hand). Replaced by real authentication later.
 * Without the dev profile this bean does not exist, so every /api call is refused with 401.
 */
@Component
@Profile("dev")
public class DevTenantFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Organisation-Id";

    private final DevOrganisation devOrganisation;

    public DevTenantFilter(DevOrganisation devOrganisation) {
        this.devOrganisation = devOrganisation;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HEADER);
        Long organisationId = header != null && header.matches("\\d{1,18}") ? Long.valueOf(header) : devOrganisation.id();
        try {
            if (organisationId != null) {
                TenantContext.set(organisationId, "dev");
            }
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
