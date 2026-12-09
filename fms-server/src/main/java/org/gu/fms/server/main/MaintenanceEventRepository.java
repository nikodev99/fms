package org.gu.fms.server.main;

import org.gu.fms.server.platform.crud.TenantRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Every query is scoped by organisation. */
public interface MaintenanceEventRepository extends TenantRepository<MaintenanceEventEntity> {

    List<MaintenanceEventEntity> findByOrganisationIdOrderByDateDescIdDesc(Long organisationId);

    boolean existsByOrganisationId(Long organisationId);

    List<MaintenanceEventEntity> findByOrganisationIdAndVehicleIdOrderByDateDescIdDesc(Long organisationId,
                                                                                       Long vehicleId);

    /**
     * Interventions recorded and not fully paid (paid = their payments neither reversed nor reversals): [count,
     * amount still due] in one row.
     */
    @Query(nativeQuery = true, value = "select cast(count(*) as bigint), cast(coalesce(sum(due), 0) as bigint) from ("
            + " select e.cost - coalesce(p.paid, 0) as due from maintenance_event e left join ("
            + " select source_id, sum(amount) as paid from financial_transaction where organisation_id = :org"
            + " and source = 'MAINTENANCE' and reversal_of_id is null and reversed_by_id is null group by source_id"
            + " ) p on p.source_id = e.id where e.organisation_id = :org and e.status = 'RECORDED') x where due > 0")
    List<Object[]> unpaid(@Param("org") long organisationId);
}
