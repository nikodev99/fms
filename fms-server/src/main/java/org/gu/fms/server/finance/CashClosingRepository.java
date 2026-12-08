package org.gu.fms.server.finance;

import org.gu.fms.domain.finance.ClosingStatus;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** Every query is scoped by organisation. */
public interface CashClosingRepository extends TenantRepository<CashClosingEntity> {

    /** Last closing in force of an account: it locks the account up to its date and is the only one to reopen. */
    Optional<CashClosingEntity> findFirstByOrganisationIdAndAccountIdAndStatusOrderByDateDesc(
            Long organisationId, Long accountId, ClosingStatus status);

    List<CashClosingEntity> findByOrganisationIdAndAccountIdOrderByDateDescIdDesc(Long organisationId, Long accountId);

    List<CashClosingEntity> findTop50ByOrganisationIdOrderByClosedAtDesc(Long organisationId);

    boolean existsByOrganisationIdAndAccountId(Long organisationId, Long accountId);

    boolean existsByOrganisationId(Long organisationId);

    /** First period start as an epoch day, or null. */
    @Query(nativeQuery = true, value = "select cast(min(period_start) - date '1970-01-01' as bigint) from cash_closing"
            + " where organisation_id = :org")
    Long firstDate(@Param("org") long organisationId);
}
