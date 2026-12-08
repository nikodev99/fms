package org.gu.fms.server.main;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;

/** Every query is scoped by organisation. */
public interface MaintenancePlanRepository extends TenantRepository<MaintenancePlanEntity> {

    List<MaintenancePlanEntity> findByOrganisationId(Long organisationId);

    /** Another active plan for the same vehicle and type (one active plan per pair, like the desktop). */
    boolean existsByOrganisationIdAndVehicleIdAndTypeIdAndActiveTrueAndIdNot(Long organisationId, Long vehicleId,
                                                                             Long typeId, Long id);

    boolean existsByOrganisationIdAndVehicleIdAndTypeIdAndActiveTrue(Long organisationId, Long vehicleId, Long typeId);
}
