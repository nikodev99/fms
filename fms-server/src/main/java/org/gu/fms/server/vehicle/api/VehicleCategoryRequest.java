package org.gu.fms.server.vehicle.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

/**
 * Body of POST /api/vehicle-categories and PUT /api/vehicle-categories/{id}.
 *
 * @param sortOrder display order, smallest first (default 0)
 * @param active    proposed for new vehicles (default true)
 */
public record VehicleCategoryRequest(Long version, String name, Integer sortOrder, Boolean active)
        implements VersionedRequest {
}
