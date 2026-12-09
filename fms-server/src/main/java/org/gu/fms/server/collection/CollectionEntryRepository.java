package org.gu.fms.server.collection;

import org.gu.fms.server.platform.crud.TenantRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

/** Every query is scoped by organisation. */
public interface CollectionEntryRepository extends TenantRepository<CollectionEntryEntity> {

    List<CollectionEntryEntity> findByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(Long organisationId,
                                                                                        LocalDate from, LocalDate to);

    boolean existsByOrganisationId(Long organisationId);

    /** First date as an epoch day, or null. */
    @Query(nativeQuery = true, value = "select cast(min(entry_date) - date '1970-01-01' as bigint) from collection_entry"
            + " where organisation_id = :org")
    Long firstDate(@Param("org") long organisationId);

    /** Received from a driver in [from, to]: collections minus credit notes (base of the commission). */
    @Query(nativeQuery = true, value = "select cast(coalesce(sum(case when kind = 'CREDIT_NOTE' then -amount else amount end),"
            + " 0) as bigint) from collection_entry where organisation_id = :org and driver_id = :driver"
            + " and entry_date between :from and :to")
    long receivedBetween(@Param("org") long organisationId, @Param("driver") long driverId,
                         @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Drivers who paid (or got a credit note) in [from, to]. */
    @Query(nativeQuery = true, value = "select distinct driver_id from collection_entry where organisation_id = :org"
            + " and entry_date between :from and :to")
    List<Long> driversBetween(@Param("org") long organisationId, @Param("from") LocalDate from,
                              @Param("to") LocalDate to);
}