package org.gu.fms.server.employee;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;
import java.util.Optional;

/** Every query is scoped by organisation. */
public interface EmployeeRepository extends TenantRepository<EmployeeEntity> {

    List<EmployeeEntity> findByOrganisationIdOrderByLastNameAscFirstNameAsc(Long organisationId);

    Optional<EmployeeEntity> findByOrganisationIdAndUserId(Long organisationId, Long userId);

    boolean existsByOrganisationIdAndUserIdAndIdNot(Long organisationId, Long userId, Long id);

    boolean existsByOrganisationIdAndUserId(Long organisationId, Long userId);
}
