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

    /** Owed per loan of the Emprunts GL, all time: [loan id, sum] (ADR SaaS-012). */
    @Query(nativeQuery = true, value = "select loan_id, cast(sum(amount) as bigint) from fund_due"
            + " where organisation_id = :org and loan_id is not null group by loan_id")
    List<Object[]> owedByLoan(@Param("org") long organisationId);

    /** Received per loan of the Emprunts GL, all time (its allocations): [loan id, sum]. */
    @Query(nativeQuery = true, value = "select loan_id, cast(sum(amount) as bigint) from fund_entry"
            + " where organisation_id = :org and loan_id is not null and kind = 'ALLOCATION' group by loan_id")
    List<Object[]> receivedByLoan(@Param("org") long organisationId);

    /** Owed per loan created on [from, to]: [loan id, sum]. */
    @Query(nativeQuery = true, value = "select loan_id, cast(sum(amount) as bigint) from fund_due"
            + " where organisation_id = :org and loan_id is not null and due_date between :from and :to"
            + " group by loan_id")
    List<Object[]> owedByLoanBetween(@Param("org") long organisationId, @Param("from") LocalDate from,
                                     @Param("to") LocalDate to);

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

    /** Shares owed per envelope dated on [from, to] (the day's dues, ADR SaaS-014): [fund id, sum]. */
    @Query(nativeQuery = true, value = "select fund_id, cast(sum(amount) as bigint) from fund_due"
            + " where organisation_id = :org and kind = 'SHARE' and loan_id is null and due_date between :from and :to"
            + " group by fund_id")
    List<Object[]> sharesBetween(@Param("org") long organisationId, @Param("from") LocalDate from,
                                 @Param("to") LocalDate to);

    /** Shares owed per loan dated on [from, to]: [loan id, sum]. */
    @Query(nativeQuery = true, value = "select loan_id, cast(sum(amount) as bigint) from fund_due"
            + " where organisation_id = :org and kind = 'SHARE' and loan_id is not null"
            + " and due_date between :from and :to group by loan_id")
    List<Object[]> loanSharesBetween(@Param("org") long organisationId, @Param("from") LocalDate from,
                                     @Param("to") LocalDate to);

    /** What the collections of [from, to] gave per envelope to the day's dues (not to the late): [fund id, sum]. */
    @Query(nativeQuery = true, value = "select fund_id, cast(sum(amount) as bigint) from fund_entry"
            + " where organisation_id = :org and kind = 'ALLOCATION' and loan_id is null"
            + " and coalesce(basis, '') <> 'fund.basis.late' and entry_date between :from and :to group by fund_id")
    List<Object[]> dayReceivedBetween(@Param("org") long organisationId, @Param("from") LocalDate from,
                                      @Param("to") LocalDate to);

    /** The same per loan: [loan id, sum]. */
    @Query(nativeQuery = true, value = "select loan_id, cast(sum(amount) as bigint) from fund_entry"
            + " where organisation_id = :org and kind = 'ALLOCATION' and loan_id is not null"
            + " and coalesce(basis, '') <> 'fund.basis.late' and entry_date between :from and :to group by loan_id")
    List<Object[]> dayLoanReceivedBetween(@Param("org") long organisationId, @Param("from") LocalDate from,
                                          @Param("to") LocalDate to);

    List<FundDueEntity> findByOrganisationIdAndPayslipIdOrderByIdAsc(Long organisationId, Long payslipId);
}
