package org.gu.fms.server.vehicle.api;

import org.gu.fms.server.vehicle.VehicleCategoryEntity;

public record VehicleCategoryView(long id, long version, String name, int sortOrder, boolean active) {

    public static VehicleCategoryView of(VehicleCategoryEntity e) {
        return new VehicleCategoryView(e.getId(), e.getVersion(), e.getName(), e.getSortOrder(), e.isActive());
    }
}
