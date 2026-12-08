package org.gu.fms.server.driver;

import org.gu.fms.server.platform.crud.TenantRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

/** Every query is scoped by organisation. */
public interface DriverAssignmentRepository extends TenantRepository<DriverAssignmentEntity> {
    List<DriverAssignmentEntity> findByOrganisationIdOrderByStartDateDesc(Long organisationId);

    boolean existsByOrganisationIdAndExpectedDailyIsNotNull(Long organisationId);

    List<DriverAssignmentEntity> findByOrganisationIdAndDriverIdOrderByStartDateDesc(Long organisationId, Long driverId);

    List<DriverAssignmentEntity> findByOrganisationIdAndVehicleIdOrderByStartDateDesc(Long organisationId, Long vehicleId);

    /** Assignments of this driver or of this vehicle: the candidates for an overlap (AssignmentRules.conflicts). */
    @Query("select a from DriverAssignmentEntity a where a.organisationId = :org"
            + " and (a.driverId = :driverId or a.vehicleId = :vehicleId)")
    List<DriverAssignmentEntity> findForDriverOrVehicle(@Param("org") long organisationId,
                                                        @Param("driverId") long driverId,
                                                        @Param("vehicleId") long vehicleId);

    /** Assignments in progress or still to come for a driver (refuses the status LEFT, like the desktop). */
    @Query("select count(a) from DriverAssignmentEntity a where a.organisationId = :org and a.driverId = :driverId"
            + " and (a.endDate is null or a.endDate >= :today)")
    long countOpenForDriver(@Param("org") long organisationId, @Param("driverId") long driverId,
                            @Param("today") LocalDate today);

    @Query("select a from DriverAssignmentEntity a where a.organisationId = :org and a.startDate <= :day"
            + " and (a.endDate is null or a.endDate >= :day)")
    List<DriverAssignmentEntity> findActiveOn(@Param("org") long organisationId, @Param("day") LocalDate day);
}
