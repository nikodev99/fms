package org.gu.fms.server.loan;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;

public interface LoanRepository extends TenantRepository<LoanEntity> {

    List<LoanEntity> findByOrganisationIdOrderByIdDesc(Long organisationId);

    boolean existsByOrganisationId(Long organisationId);
}