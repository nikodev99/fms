package org.gu.fms.server.collection;

import org.gu.fms.domain.collection.LedgerSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Every query is scoped by organisation. */
public interface DriverLedgerRepository extends JpaRepository<DriverLedgerEntity, Long> {

    List<DriverLedgerEntity> findByOrganisationIdAndDriverIdOrderByDateDescIdDesc(Long organisationId, Long driverId);

    /** Balance of each driver per rubric: [driver id, rubric, sum]. */
    @Query(nativeQuery = true, value = "select driver_id, rubric, cast(sum(amount) as bigint) from driver_ledger"
            + " where organisation_id = :org group by driver_id, rubric")
    List<Object[]> balances(@Param("org") long organisationId);

    List<DriverLedgerEntity> findByOrganisationIdAndSourceAndSourceIdOrderByIdAsc(Long organisationId, LedgerSource source, Long sourceId);
}
