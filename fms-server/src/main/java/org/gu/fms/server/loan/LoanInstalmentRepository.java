package org.gu.fms.server.loan;

import org.gu.fms.domain.loan.InstalmentStatus;
import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;

/** Every query is scoped by organisation (a loan id of another organisation finds nothing). */
public interface LoanInstalmentRepository extends TenantRepository<LoanInstalmentEntity> {

    List<LoanInstalmentEntity> findByOrganisationIdAndLoanIdOrderBySeqAsc(Long organisationId, Long loanId);

    List<LoanInstalmentEntity> findByOrganisationIdOrderByLoanIdAscSeqAsc(Long organisationId);

    boolean existsByOrganisationIdAndStatus(Long organisationId, InstalmentStatus status);
}
