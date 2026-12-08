package org.gu.fms.server.main;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;

/** Every query is scoped by organisation. */
public interface MaintenanceEventRepository extends TenantRepository<MaintenanceEventEntity> {

    List<MaintenanceEventEntity> findByOrganisationIdOrderByDateDescIdDesc(Long organisationId);

    boolean existsByOrganisationId(Long organisationId);

    List<MaintenanceEventEntity> findByOrganisationIdAndVehicleIdOrderByDateDescIdDesc(Long organisationId, Long vehicleId);
}
