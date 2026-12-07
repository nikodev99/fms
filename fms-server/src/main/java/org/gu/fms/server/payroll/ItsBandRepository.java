package org.gu.fms.server.payroll;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.time.LocalDate;
import java.util.List;

public interface ItsBandRepository extends TenantRepository<ItsBandEntity> {

    List<ItsBandEntity> findByOrganisationId(Long organisationId);

    List<ItsBandEntity> findByOrganisationIdAndEffectiveFrom(Long organisationId, LocalDate effectiveFrom);
}
