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
}
