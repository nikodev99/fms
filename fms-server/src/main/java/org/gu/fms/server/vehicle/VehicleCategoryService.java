package org.gu.fms.server.vehicle;

import org.gu.fms.server.tenant.TenantContext;
import org.gu.fms.server.vehicle.api.VehicleCategoryView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Vehicle categories of the current organisation. This first slice only lists them and seeds the defaults;
 * creating, renaming, deactivating and deleting them (desktop Paramètres › Flotte) comes with the settings screens.
 */
@Service
@Transactional(readOnly = true)
public class VehicleCategoryService {

    /** Same six defaults as the desktop migration V003. */
    private static final List<String> DEFAULTS = List.of(
            "Taxi", "VTC", "Location", "Livraison", "Véhicule de société", "Autre");
    private static final List<Integer> DEFAULT_ORDER = List.of(10, 20, 30, 40, 50, 90);

    private final VehicleCategoryRepository categories;
    private final Clock clock;

    public VehicleCategoryService(VehicleCategoryRepository categories, Clock clock) {
        this.categories = categories;
        this.clock = clock;
    }

    public List<VehicleCategoryView> list(boolean activeOnly) {
        long organisationId = TenantContext.requireOrganisationId();
        return categories.findByOrganisationIdOrderBySortOrderAscNameAsc(organisationId).stream()
                .filter(c -> !activeOnly || c.isActive())
                .map(VehicleCategoryView::of)
                .toList();
    }

    /** Called when an organisation is created (today: the dev initializer; later: sign-up). */
    @Transactional
    public void seedDefaultsIfEmpty(long organisationId) {
        if (categories.existsByOrganisationId(organisationId)) {
            return;
        }
        Instant now = clock.instant();
        for (int i = 0; i < DEFAULTS.size(); i++) {
            categories.save(new VehicleCategoryEntity(organisationId, DEFAULTS.get(i), DEFAULT_ORDER.get(i), now));
        }
    }
}
