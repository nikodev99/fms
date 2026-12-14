package org.gu.fms.server.org;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface OrganizationRepository extends JpaRepository<OrganizationEntity, Long> {

    Optional<OrganizationEntity> findFirstByNameOrderByIdAsc(String name);

    /**
     * The organisation row locked until the end of the transaction: serialises operations that must not run twice
     * at once for one organisation (subscription choice after a double click, two tabs of the owner).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrganizationEntity o where o.id = :id")
    Optional<OrganizationEntity> lockById(@Param("id") long id);

    /**
     * Delivered settings of an organisation (V5 SQL function, single definition of the defaults). Inserts only into
     * empty tables: safe to call twice. Returns the number of rows inserted.
     */
    @Transactional
    @Query(value = "select fms_seed_organisation_settings(:id)", nativeQuery = true)
    int seedSettings(@Param("id") long id);

    /** Delivered values added with the fleet modules (V7 SQL function: medical certificate). Safe to call twice. */
    @Transactional
    @Query(value = "select fms_seed_organisation_fleet(:id)", nativeQuery = true)
    int seedFleetDefaults(@Param("id") long id);

    /** Delivered accounts (V8 SQL function: cash, MTN Mobile Money, Airtel Money). Safe to call twice. */
    @Transactional
    @Query(value = "select fms_seed_organisation_treasury(:id)", nativeQuery = true)
    int seedTreasury(@Param("id") long id);

    /** System category of the fees withheld at a loan's disbursement (V13 SQL function). Safe to call twice. */
    @Transactional
    @Query(value = "select fms_seed_organisation_loan_fees(:id)", nativeQuery = true)
    int seedLoanFees(@Param("id") long id);
}
