package org.gu.fms.server.payroll;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.gu.fms.domain.payroll.PayslipStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Payslips; every query is scoped by organisation. Periods are stored as the first day of the month. */
public interface PayslipRepository extends JpaRepository<PayslipEntity, Long> {

    Optional<PayslipEntity> findByIdAndOrganisationId(Long id, Long organisationId);

    List<PayslipEntity> findByOrganisationIdAndPeriodOrderByIdAsc(Long organisationId, LocalDate period);

    List<PayslipEntity> findByOrganisationIdAndPeriodBetweenOrderByPeriodAscIdAsc(Long organisationId, LocalDate from,
                                                                                  LocalDate to);

    List<PayslipEntity> findByOrganisationIdAndStatus(Long organisationId, PayslipStatus status);

    Optional<PayslipEntity> findFirstByOrganisationIdAndPeriodAndDriverIdAndStatusNot(Long organisationId,
                                                                                      LocalDate period, Long driverId,
                                                                                      PayslipStatus status);

    boolean existsByOrganisationIdAndStatusNot(Long organisationId, PayslipStatus status);

    boolean existsByOrganisationId(Long organisationId);

    /** First month with a payslip not cancelled, as an epoch day of its first day; null without one. */
    @Query(nativeQuery = true, value = "select cast(min(period) - date '1970-01-01' as bigint) from payslip"
            + " where organisation_id = :org and status <> 'CANCELLED'")
    Long firstPeriod(@Param("org") long organisationId);
}
