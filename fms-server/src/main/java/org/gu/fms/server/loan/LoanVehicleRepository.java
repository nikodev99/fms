package org.gu.fms.server.loan;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanVehicleRepository extends JpaRepository<LoanVehicleEntity, LoanVehicleEntity.Key> {

    List<LoanVehicleEntity> findByOrganisationId(Long organisationId);

    List<LoanVehicleEntity> findByIdLoanId(Long loanId);

    void deleteByIdLoanId(Long loanId);
}
