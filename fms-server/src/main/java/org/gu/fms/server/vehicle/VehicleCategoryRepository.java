package org.gu.fms.server.vehicle;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VehicleCategoryRepository extends JpaRepository<VehicleCategoryEntity, Long> {

    List<VehicleCategoryEntity> findByOrganisationIdOrderBySortOrderAscNameAsc(Long organisationId);

    Optional<VehicleCategoryEntity> findByIdAndOrganisationId(Long id, Long organisationId);

    boolean existsByOrganisationId(Long organisationId);
}
