package org.gu.fms.server.fund;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface FundDueRepository extends JpaRepository<FundDueEntity, Long> {

    /** Owed per envelope, all time: [fund id, sum]. */
    @Query(nativeQuery = true, value = "select fund_id, cast(sum(amount) as bigint) from fund_due"
            + " where organisation_id = :org group by fund_id")
    List<Object[]> owed(@Param("org") long organisationId);

    /**
     * Really received per envelope, all time: allocations, withholdings and releases (the owner's transfers and the
     * outflows are not what the collections owe): [fund id, sum].
     */
    @Query(nativeQuery = true, value = "select fund_id, cast(sum(amount) as bigint) from fund_entry"
            + " where organisation_id = :org and kind in ('ALLOCATION', 'WITHHOLDING', 'RELEASE') group by fund_id")
    List<Object[]> received(@Param("org") long organisationId);

    /** Shares owed for a driver in a month, by envelope: [fund id, sum]. */
    @Query(nativeQuery = true, value = "select fund_id, cast(sum(amount) as bigint) from fund_due"
            + " where organisation_id = :org and kind = 'SHARE' and driver_id = :payee"
            + " and due_date between :from and :to group by fund_id")
    List<Object[]> driverShares(@Param("org") long organisationId, @Param("payee") long driverId,
                                @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Shares owed for an employee in a month, by envelope: [fund id, sum]. */
    @Query(nativeQuery = true, value = "select fund_id, cast(sum(amount) as bigint) from fund_due"
            + " where organisation_id = :org and kind = 'SHARE' and employee_id = :payee"
            + " and due_date between :from and :to group by fund_id")
    List<Object[]> employeeShares(@Param("org") long organisationId, @Param("payee") long employeeId,
                                  @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Owed per envelope created on [from, to]: [fund id, sum] (the month's dues of the envelopes page). */
    @Query(nativeQuery = true, value = "select fund_id, cast(sum(amount) as bigint) from fund_due"
            + " where organisation_id = :org and due_date between :from and :to group by fund_id")
    List<Object[]> owedBetween(@Param("org") long organisationId, @Param("from") LocalDate from,
                               @Param("to") LocalDate to);

    List<FundDueEntity> findByOrganisationIdAndPayslipIdOrderByIdAsc(Long organisationId, Long payslipId);
}
