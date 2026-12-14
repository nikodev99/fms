package org.gu.fms.server.fund;

import org.gu.fms.domain.fund.FundEntryKind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface FundEntryRepository extends JpaRepository<FundEntryEntity, Long> {

    /** Date of the latest movement of the organisation's envelopes; null without any. */
    @Query(nativeQuery = true, value = "select max(entry_date) from fund_entry where organisation_id = :org")
    LocalDate lastDate(@Param("org") long organisationId);

    /** Balance per fund: [fund id, sum]. */
    @Query(nativeQuery = true, value = "select fund_id, cast(sum(amount) as bigint) from fund_entry"
            + " where organisation_id = :org group by fund_id")
    List<Object[]> balances(@Param("org") long organisationId);

    /** Balance per loan inside the Emprunts GL: [loan id, sum] (transfers to the GL itself carry no loan). */
    @Query(nativeQuery = true, value = "select loan_id, cast(sum(amount) as bigint) from fund_entry"
            + " where organisation_id = :org and loan_id is not null group by loan_id")
    List<Object[]> loanBalances(@Param("org") long organisationId);

    /** Movements of [from, to] per loan and kind: [loan id, kind, sum]. */
    @Query(nativeQuery = true, value = "select loan_id, kind, cast(sum(amount) as bigint) from fund_entry"
            + " where organisation_id = :org and loan_id is not null and entry_date between :from and :to"
            + " group by loan_id, kind")
    List<Object[]> loanMovements(@Param("org") long organisationId, @Param("from") LocalDate from,
                                 @Param("to") LocalDate to);

    /** Movements of [from, to] per fund and kind: [fund id, kind, sum]. */
    @Query(nativeQuery = true, value = "select fund_id, kind, cast(sum(amount) as bigint) from fund_entry"
            + " where organisation_id = :org and entry_date between :from and :to group by fund_id, kind")
    List<Object[]> movements(@Param("org") long organisationId, @Param("from") LocalDate from,
                             @Param("to") LocalDate to);

    List<FundEntryEntity> findByOrganisationIdAndFundIdAndDateBetweenOrderByDateDescIdDesc(Long organisationId,
                                                                                           Long fundId, LocalDate from,
                                                                                           LocalDate to);

    Optional<FundEntryEntity> findFirstByOrganisationIdAndTransactionIdAndKind(Long organisationId, Long transactionId,
                                                                               FundEntryKind kind);

    List<FundEntryEntity> findByOrganisationIdAndKindAndDate(Long organisationId, FundEntryKind kind, LocalDate date);

    List<FundEntryEntity> findByOrganisationIdAndPayslipIdOrderByIdAsc(Long organisationId, Long payslipId);

    List<FundEntryEntity> findByOrganisationIdAndTransactionIdIn(Long organisationId, List<Long> transactionIds);
}