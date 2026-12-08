package org.gu.fms.server.finance;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.time.LocalDate;
import java.util.List;

/** Every query is scoped by organisation. */
public interface AccountTransferRepository extends TenantRepository<AccountTransferEntity> {

    List<AccountTransferEntity> findByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(Long organisationId, LocalDate from, LocalDate to);
}
