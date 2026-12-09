package org.gu.fms.server.payroll;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Contribution lines of payslips (the payslip id is already scoped by organisation by the caller). */
public interface PayslipLineRepository extends JpaRepository<PayslipLineEntity, Long> {

    List<PayslipLineEntity> findByPayslipIdOrderByPositionAsc(Long payslipId);

    List<PayslipLineEntity> findByPayslipIdInOrderByPayslipIdAscPositionAsc(Collection<Long> payslipIds);

    void deleteByPayslipId(Long payslipId);
}
