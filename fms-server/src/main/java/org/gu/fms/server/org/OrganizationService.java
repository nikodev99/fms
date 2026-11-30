package org.gu.fms.server.org;

import org.gu.fms.server.tenant.NoTenantException;
import org.gu.fms.server.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

@Service
@Transactional(readOnly = true)
public class OrganizationService {

    private final OrganizationRepository organisations;
    private final Clock clock;

    public OrganizationService(OrganizationRepository organisations, Clock clock) {
        this.organisations = organisations;
        this.clock = clock;
    }

    /** Organisation of the current request; a tenant id that does not exist is treated as unauthenticated. */
    public OrganizationEntity current() {
        long id = TenantContext.requireOrganisationId();
        return organisations.findById(id).orElseThrow(NoTenantException::new);
    }

    /** Today's date in the organization's time zone (business dates never use the server zone). */
    public LocalDate today(OrganizationEntity organisation) {
        return LocalDate.now(clock.withZone(organisation.zone()));
    }
}
