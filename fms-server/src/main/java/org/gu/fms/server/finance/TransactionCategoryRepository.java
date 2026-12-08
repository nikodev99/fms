package org.gu.fms.server.finance;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;
import java.util.Optional;

public interface TransactionCategoryRepository extends TenantRepository<TransactionCategoryEntity> {

    List<TransactionCategoryEntity> findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(Long organisationId);

    /** System category by its code (SystemCategory): the only stable reference, the name can be renamed. */
    Optional<TransactionCategoryEntity> findByOrganisationIdAndCode(Long organisationId, String code);

    boolean existsByOrganisationIdAndNameIgnoreCase(Long organisationId, String name);

    boolean existsByOrganisationIdAndNameIgnoreCaseAndIdNot(Long organisationId, String name, Long id);
}
