package org.gu.fms.server.fund;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;

public interface CompanyTaxRepository extends TenantRepository<CompanyTaxEntity> {

    List<CompanyTaxEntity> findByOrganisationIdOrderByNameAsc(Long organisationId);

    boolean existsByOrganisationIdAndNameIgnoreCase(Long organisationId, String name);

    boolean existsByOrganisationIdAndNameIgnoreCaseAndIdNot(Long organisationId, String name, Long id);
}
