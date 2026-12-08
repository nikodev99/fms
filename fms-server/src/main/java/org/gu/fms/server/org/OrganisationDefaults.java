package org.gu.fms.server.org;

import org.gu.fms.server.vehicle.VehicleCategoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Delivered values of a new organisation, the SaaS twin of the desktop migrations: vehicle categories, document and
 * maintenance types, transaction categories, payroll contributions, ITS scale and simple settings (V5 function
 * {@code fms_seed_organisation_settings}, also run by V5 for the organisations that existed before; V7
 * {@code fms_seed_organisation_fleet}: medical certificate). Calling it twice
 * changes nothing.
 */
@Service
public class OrganisationDefaults {

    private final VehicleCategoryService categories;
    private final OrganizationRepository organisations;

    public OrganisationDefaults(VehicleCategoryService categories, OrganizationRepository organisations) {
        this.categories = categories;
        this.organisations = organisations;
    }

    @Transactional
    public void seed(long organisationId) {
        categories.seedDefaultsIfEmpty(organisationId);
        organisations.seedSettings(organisationId);
        organisations.seedFleetDefaults(organisationId);
        organisations.seedTreasury(organisationId);
    }
}
