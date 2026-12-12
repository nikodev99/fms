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

    /** Expected of the validated days per month in [from, to]: [epoch day of the month's first day, total]. */
    @Query(nativeQuery = true, value = "select cast(cast(date_trunc('month', cast(point_date as timestamp)) as date) - date '1970-01-01' as bigint),"
            + " cast(sum(expected) as bigint) from daily_point"
            + " where organisation_id = :org and point_date between :from and :to group by 1")
    List<Object[]> expectedByMonth(@Param("org") long organisationId, @Param("from") LocalDate from,
                                   @Param("to") LocalDate to);

    /** Expected and received of the validated days of [from, to]: one row [expected, received]. */
    @Query(nativeQuery = true, value = "select cast(coalesce(sum(expected), 0) as bigint),"
            + " cast(coalesce(sum(received), 0) as bigint) from daily_point"
            + " where organisation_id = :org and point_date between :from and :to")
    List<Object[]> sums(@Param("org") long organisationId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Last validated day as an epoch day, or null. */
    @Query(nativeQuery = true, value = "select cast(max(point_date) - date '1970-01-01' as bigint) from daily_point"
            + " where organisation_id = :org")
    Long lastDate(@Param("org") long organisationId);

    /** First date as an epoch day, or null. */
    @Query(nativeQuery = true, value = "select cast(min(point_date) - date '1970-01-01' as bigint) from daily_point"
            + " where organisation_id = :org")
    Long firstDate(@Param("org") long organisationId);
}
