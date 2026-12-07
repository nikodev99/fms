package org.gu.fms.server.allocation;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;

public interface AllocationRuleRepository extends TenantRepository<AllocationRuleEntity> {

    List<AllocationRuleEntity> findByOrganisationIdOrderByNameAsc(Long organisationId);

    boolean existsByOrganisationIdAndNameIgnoreCase(Long organisationId, String name);

    boolean existsByOrganisationIdAndNameIgnoreCaseAndIdNot(Long organisationId, String name, Long id);

    /** A provision in an amount exists (Settings › Regional: the currency is then frozen). */
    boolean existsByOrganisationIdAndAmountIsNotNull(Long organisationId);
}
