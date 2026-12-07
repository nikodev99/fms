package org.gu.fms.server.vehicle;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;
import java.util.Optional;

public interface VehicleCategoryRepository extends TenantRepository<VehicleCategoryEntity> {

    List<VehicleCategoryEntity> findByOrganisationIdOrderBySortOrderAscNameAsc(Long organisationId);

    Optional<VehicleCategoryEntity> findByIdAndOrganisationId(Long id, Long organisationId);

    boolean existsByOrganisationId(Long organisationId);

    boolean existsByOrganisationIdAndNameIgnoreCase(Long organisationId, String name);

    boolean existsByOrganisationIdAndNameIgnoreCaseAndIdNot(Long organisationId, String name, Long id);
}
