package org.gu.fms.server.fund;

import org.gu.fms.domain.fund.FundKind;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FundRepository extends JpaRepository<FundEntity, Long> {

    List<FundEntity> findByOrganisationIdOrderByIdAsc(Long organisationId);

    Optional<FundEntity> findByIdAndOrganisationId(Long id, Long organisationId);

    Optional<FundEntity> findFirstByOrganisationIdAndKind(Long organisationId, FundKind kind);

    Optional<FundEntity> findByOrganisationIdAndLoanId(Long organisationId, Long loanId);
}
