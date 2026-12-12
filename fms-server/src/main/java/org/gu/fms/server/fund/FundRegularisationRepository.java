package org.gu.fms.server.fund;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface FundRegularisationRepository extends JpaRepository<FundRegularisationEntity, Long> {

    List<FundRegularisationEntity> findByOrganisationIdAndPeriodBetweenOrderByIdDesc(Long organisationId, LocalDate from, LocalDate to);

    List<FundRegularisationEntity> findByOrganisationIdAndPayslipIdAndReversalOfIdIsNull(Long organisationId, Long payslipId);
}
