package org.gu.fms.server.payroll;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.time.LocalDate;
import java.util.List;

public interface PayrollContributionRepository extends TenantRepository<PayrollContributionEntity> {

    List<PayrollContributionEntity> findByOrganisationIdOrderByCodeAscEffectiveFromDesc(Long organisationId);

    boolean existsByOrganisationIdAndCodeAndEffectiveFrom(Long organisationId, String code, LocalDate effectiveFrom);

    boolean existsByOrganisationIdAndCodeAndEffectiveFromAndIdNot(Long organisationId, String code, LocalDate effectiveFrom, Long id);
}
