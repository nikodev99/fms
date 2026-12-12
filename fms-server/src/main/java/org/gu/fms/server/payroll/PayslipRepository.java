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

    /** Payees whose payslip of a month is validated or paid: [driver id, employee id]. */
    @Query(nativeQuery = true, value = "select driver_id, employee_id from payslip where organisation_id = :org"
            + " and period = :period and status in ('VALIDATED', 'PAID')")
    List<Object[]> settled(@Param("org") long organisationId, @Param("period") LocalDate period);

    Optional<PayslipEntity> findFirstByOrganisationIdAndPeriodAndDriverIdAndStatusNot(Long organisationId,
                                                                                      LocalDate period, Long driverId,
                                                                                      PayslipStatus status);

    Optional<PayslipEntity> findFirstByOrganisationIdAndPeriodAndEmployeeIdAndStatusNot(Long organisationId,
                                                                                        LocalDate period, Long employeeId,
                                                                                        PayslipStatus status);

    boolean existsByOrganisationIdAndEmployeeId(Long organisationId, Long employeeId);

    boolean existsByOrganisationIdAndStatusNot(Long organisationId, PayslipStatus status);

    boolean existsByOrganisationId(Long organisationId);

    /**
     * Payslips validated or paid of the months [from, to] (first days), per month: [epoch day of the period, employer
     * cost, shortages recovered]. What the operating result counts.
     */
    @Query(nativeQuery = true, value = "select cast(period - date '1970-01-01' as bigint),"
            + " cast(coalesce(sum(employer_cost), 0) as bigint), cast(coalesce(sum(shortage_recovered), 0) as bigint)"
            + " from payslip where organisation_id = :org and period between :from and :to"
            + " and status in ('VALIDATED', 'PAID') group by period")
    List<Object[]> costByMonth(@Param("org") long organisationId, @Param("from") LocalDate from,
                               @Param("to") LocalDate to);

    /** Employer cost of the validated or paid payslips of drivers, months [from, to]: [driver id, cost]. */
    @Query(nativeQuery = true, value = "select driver_id, cast(coalesce(sum(employer_cost), 0) as bigint) from payslip"
            + " where organisation_id = :org and driver_id is not null and period between :from and :to"
            + " and status in ('VALIDATED', 'PAID') group by driver_id")
    List<Object[]> driverCost(@Param("org") long organisationId, @Param("from") LocalDate from,
                              @Param("to") LocalDate to);

    /** Net payable of the payslips not cancelled of a month: total. */
    @Query(nativeQuery = true, value = "select cast(coalesce(sum(net_payable), 0) as bigint) from payslip"
            + " where organisation_id = :org and period = :period and status <> 'CANCELLED'")
    Long netOfMonth(@Param("org") long organisationId, @Param("period") LocalDate period);

    /** First month with a payslip not cancelled, as an epoch day of its first day; null without one. */
    @Query(nativeQuery = true, value = "select cast(min(period) - date '1970-01-01' as bigint) from payslip"
            + " where organisation_id = :org and status <> 'CANCELLED'")
    Long firstPeriod(@Param("org") long organisationId);
}