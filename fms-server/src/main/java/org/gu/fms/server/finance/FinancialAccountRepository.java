package org.gu.fms.server.finance;

import jakarta.persistence.LockModeType;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** Every query is scoped by organisation. */
public interface FinancialAccountRepository extends TenantRepository<FinancialAccountEntity> {

    List<FinancialAccountEntity> findByOrganisationIdOrderByIdAsc(Long organisationId);

    /**
     * The account row locked until the end of the transaction: every write that moves its balance takes it first, so
     * two cashiers cannot both spend the last franc (the "never negative" check reads a balance nobody else changes).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from FinancialAccountEntity a where a.id = :id and a.organisationId = :org")
    Optional<FinancialAccountEntity> lock(@Param("org") long organisationId, @Param("id") long id);

    @Query(nativeQuery = true, value = "select count(*) > 0 from financial_account"
            + " where organisation_id = :org and lower(name) = lower(:name) and (:id < 0 or id <> :id)")
    boolean nameTaken(@Param("org") long organisationId, @Param("name") String name, @Param("id") long excludedId);

    /** An amount is recorded (Settings › Regional freezes the currency). */
    @Query(nativeQuery = true, value = "select count(*) > 0 from financial_account"
            + " where organisation_id = :org and opening_balance <> 0")
    boolean anyOpeningBalance(@Param("org") long organisationId);
}
