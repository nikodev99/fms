package org.gu.fms.server.finance;

import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * The cash ledger. Every query is scoped by organisation (an account id or a source id of another organisation finds
 * nothing). Sums are cast to bigint and dates returned as epoch days, so the native results are plain numbers
 * whatever the JDBC driver maps dates to.
 */
public interface FinancialTransactionRepository extends TenantRepository<FinancialTransactionEntity> {

    String SIGNED = "case when direction = 'INFLOW' then amount else -amount end";

    List<FinancialTransactionEntity> findByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(Long organisationId,
                                                                                             LocalDate from, LocalDate to);

    List<FinancialTransactionEntity> findByOrganisationIdAndSourceAndSourceIdOrderByIdAsc(
            Long organisationId, TransactionSource source, Long sourceId);

    List<FinancialTransactionEntity> findByOrganisationIdAndSourceOrderByDateDescIdDesc(Long organisationId,
                                                                                        TransactionSource source);

    boolean existsByOrganisationIdAndAccountId(Long organisationId, Long accountId);

    boolean existsByOrganisationId(Long organisationId);

    /** Sum of the movements of an account (without its opening balance). */
    @Query(nativeQuery = true, value = "select cast(coalesce(sum(" + SIGNED + "), 0) as bigint) from financial_transaction"
            + " where organisation_id = :org and account_id = :account")
    long signedTotal(@Param("org") long organisationId, @Param("account") long accountId);

    /** Same, up to the end of {@code upTo}. */
    @Query(nativeQuery = true, value = "select cast(coalesce(sum(" + SIGNED + "), 0) as bigint) from financial_transaction"
            + " where organisation_id = :org and account_id = :account and tx_date <= :upTo")
    long signedTotalUpTo(@Param("org") long organisationId, @Param("account") long accountId,
                         @Param("upTo") LocalDate upTo);

    /** Movements per day from {@code from} on: [epoch day, signed total], in date order. */
    @Query(nativeQuery = true, value = "select cast(tx_date - date '1970-01-01' as bigint),"
            + " cast(sum(" + SIGNED + ") as bigint) from financial_transaction"
            + " where organisation_id = :org and account_id = :account and tx_date >= :from"
            + " group by tx_date order by tx_date")
    List<Object[]> dailyTotalsFrom(@Param("org") long organisationId, @Param("account") long accountId,
                                   @Param("from") LocalDate from);

    /** Movements per account: [account id, signed total]. */
    @Query(nativeQuery = true, value = "select account_id, cast(sum(" + SIGNED + ") as bigint) from financial_transaction"
            + " where organisation_id = :org group by account_id")
    List<Object[]> totalsByAccount(@Param("org") long organisationId);

    /** Figures of [from, to] for an account: [inflows, outflows, transfers in, transfers out] (one row). */
    @Query(nativeQuery = true, value = "select"
            + " cast(coalesce(sum(case when nature <> 'TRANSFER' and direction = 'INFLOW' then amount end), 0) as bigint),"
            + " cast(coalesce(sum(case when nature <> 'TRANSFER' and direction = 'OUTFLOW' then amount end), 0) as bigint),"
            + " cast(coalesce(sum(case when nature = 'TRANSFER' and direction = 'INFLOW' then amount end), 0) as bigint),"
            + " cast(coalesce(sum(case when nature = 'TRANSFER' and direction = 'OUTFLOW' then amount end), 0) as bigint)"
            + " from financial_transaction where organisation_id = :org and account_id = :account"
            + " and tx_date between :from and :to")
    List<Object[]> figures(@Param("org") long organisationId, @Param("account") long accountId,
                           @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Paid amount per object of a module (neither reversed nor a reversal): [source id, amount]. */
    @Query(nativeQuery = true, value = "select source_id, cast(sum(amount) as bigint) from financial_transaction"
            + " where organisation_id = :org and source = :source and reversal_of_id is null"
            + " and reversed_by_id is null group by source_id")
    List<Object[]> paidBySource(@Param("org") long organisationId, @Param("source") String source);

    @Query(nativeQuery = true, value = "select cast(coalesce(sum(amount), 0) as bigint) from financial_transaction"
            + " where organisation_id = :org and source = :source and source_id = :sourceId"
            + " and reversal_of_id is null and reversed_by_id is null")
    long paidFor(@Param("org") long organisationId, @Param("source") String source, @Param("sourceId") long sourceId);

    /**
     * Totals of [from, to] grouped by month, category, nature, direction and vehicle (dashboard): [epoch day of the
     * month's first day, category id, nature, direction, vehicle id or null, signed total].
     */
    @Query(nativeQuery = true, value = "select cast(cast(date_trunc('month', cast(tx_date as timestamp)) as date) - date '1970-01-01' as bigint),"
            + " category_id, nature, direction, vehicle_id, cast(sum(" + SIGNED + ") as bigint) from financial_transaction"
            + " where organisation_id = :org and tx_date between :from and :to group by 1, 2, 3, 4, 5")
    List<Object[]> monthlyTotals(@Param("org") long organisationId, @Param("from") LocalDate from,
                                 @Param("to") LocalDate to);

    /**
     * Totals of [from, to] recorded on a vehicle, grouped by vehicle, category, nature, direction and whether they pay
     * an intervention (vehicle profitability): [vehicle id, category id, nature, direction, repair (0/1), signed].
     */
    @Query(nativeQuery = true, value = "select vehicle_id, category_id, nature, direction,"
            + " cast(case when source = 'MAINTENANCE' then 1 else 0 end as integer), cast(sum(" + SIGNED + ") as bigint)"
            + " from financial_transaction where organisation_id = :org and vehicle_id is not null"
            + " and tx_date between :from and :to group by 1, 2, 3, 4, 5")
    List<Object[]> vehicleTotals(@Param("org") long organisationId, @Param("from") LocalDate from,
                                 @Param("to") LocalDate to);

    List<FinancialTransactionEntity> findTop8ByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(Long organisationId,
                                                                                                 LocalDate from, LocalDate to);

    long countByOrganisationIdAndDateBetween(Long organisationId, LocalDate from, LocalDate to);

    /** First date of the ledger as an epoch day, or null. */
    @Query(nativeQuery = true, value = "select cast(min(tx_date) - date '1970-01-01' as bigint) from financial_transaction"
            + " where organisation_id = :org")
    Long firstDate(@Param("org") long organisationId);
}
