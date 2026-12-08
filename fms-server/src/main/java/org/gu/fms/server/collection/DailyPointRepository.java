package org.gu.fms.server.collection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

/** Every query is scoped by organisation. */
public interface DailyPointRepository extends JpaRepository<DailyPointEntity, Long> {

    List<DailyPointEntity> findByOrganisationIdAndDateBetween(Long organisationId, LocalDate from, LocalDate to);

    boolean existsByOrganisationIdAndDriverIdAndDate(Long organisationId, Long driverId, LocalDate date);

    boolean existsByOrganisationId(Long organisationId);

    /** First date as an epoch day, or null. */
    @Query(nativeQuery = true, value = "select cast(min(point_date) - date '1970-01-01' as bigint) from daily_point"
            + " where organisation_id = :org")
    Long firstDate(@Param("org") long organisationId);
}
