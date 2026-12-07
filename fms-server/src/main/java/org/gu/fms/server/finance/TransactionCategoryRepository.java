package org.gu.fms.server.finance;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;

public interface TransactionCategoryRepository extends TenantRepository<TransactionCategoryEntity> {

    List<TransactionCategoryEntity> findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(Long organisationId);

    boolean existsByOrganisationIdAndNameIgnoreCase(Long organisationId, String name);

    boolean existsByOrganisationIdAndNameIgnoreCaseAndIdNot(Long organisationId, String name, Long id);
}
