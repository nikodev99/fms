package org.gu.fms.server.main;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;

public interface MaintenanceTypeRepository extends TenantRepository<MaintenanceTypeEntity> {

    List<MaintenanceTypeEntity> findByOrganisationIdOrderByKindAscNameAsc(Long organisationId);

    boolean existsByOrganisationIdAndNameIgnoreCase(Long organisationId, String name);

    boolean existsByOrganisationIdAndNameIgnoreCaseAndIdNot(Long organisationId, String name, Long id);
}
