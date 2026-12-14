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

    /** Received per month in [from, to] (collections minus credit notes): [epoch day of the month's first day, total]. */
    @Query(nativeQuery = true, value = "select cast(cast(date_trunc('month', cast(entry_date as timestamp)) as date) - date '1970-01-01' as bigint),"
            + " cast(sum(case when kind = 'CREDIT_NOTE' then -amount else amount end) as bigint) from collection_entry"
            + " where organisation_id = :org and entry_date between :from and :to group by 1")
    List<Object[]> receivedByMonth(@Param("org") long organisationId, @Param("from") LocalDate from,
                                   @Param("to") LocalDate to);

    /** Days of [from, to] on which each vehicle brought money in (net of credit notes): [vehicle id, days]. */
    @Query(nativeQuery = true, value = "select vehicle_id, count(*) from (select vehicle_id, entry_date,"
            + " sum(case when kind = 'CREDIT_NOTE' then -amount else amount end) as net from collection_entry"
            + " where organisation_id = :org and vehicle_id is not null and entry_date between :from and :to"
            + " group by vehicle_id, entry_date) d where net > 0 group by vehicle_id")
    List<Object[]> activeDaysByVehicle(@Param("org") long organisationId, @Param("from") LocalDate from,
                                       @Param("to") LocalDate to);

    /** Received in [from, to] per driver and vehicle: [driver id, vehicle id, total]. */
    @Query(nativeQuery = true, value = "select driver_id, vehicle_id,"
            + " cast(sum(case when kind = 'CREDIT_NOTE' then -amount else amount end) as bigint) from collection_entry"
            + " where organisation_id = :org and vehicle_id is not null and entry_date between :from and :to"
            + " group by driver_id, vehicle_id")
    List<Object[]> byDriverAndVehicle(@Param("org") long organisationId, @Param("from") LocalDate from,
                                      @Param("to") LocalDate to);

    /** Received in [from, to] per driver: [driver id, total]. */
    @Query(nativeQuery = true, value = "select driver_id,"
            + " cast(sum(case when kind = 'CREDIT_NOTE' then -amount else amount end) as bigint) from collection_entry"
            + " where organisation_id = :org and entry_date between :from and :to group by driver_id")
    List<Object[]> byDriver(@Param("org") long organisationId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Received on a day per driver and vehicle (vehicle null if none): [driver id, vehicle id, total]. */
    @Query(nativeQuery = true, value = "select driver_id, vehicle_id,"
            + " cast(sum(case when kind = 'CREDIT_NOTE' then -amount else amount end) as bigint) from collection_entry"
            + " where organisation_id = :org and entry_date = :day group by driver_id, vehicle_id")
    List<Object[]> ofDay(@Param("org") long organisationId, @Param("day") LocalDate day);

    /** Drivers who paid (or got a credit note) in [from, to]. */
    @Query(nativeQuery = true, value = "select distinct driver_id from collection_entry where organisation_id = :org"
            + " and entry_date between :from and :to")
    List<Long> driversBetween(@Param("org") long organisationId, @Param("from") LocalDate from,
                              @Param("to") LocalDate to);
}