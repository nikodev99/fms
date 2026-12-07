package org.gu.fms.server.vehicle;

import org.gu.fms.domain.vehicle.VehicleStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Every query is scoped by organisation: there is no method that reads vehicles across tenants. */
public interface VehicleRepository extends JpaRepository<VehicleEntity, Long> {

    List<VehicleEntity> findByOrganisationIdOrderByRegistrationAsc(Long organisationId);

    Optional<VehicleEntity> findByIdAndOrganisationId(Long id, Long organisationId);

    boolean existsByOrganisationIdAndRegistration(Long organisationId, String registration);

    boolean existsByOrganisationIdAndRegistrationAndIdNot(Long organisationId, String registration, Long id);

    long countByOrganisationIdAndStatusNotIn(Long organisationId, Collection<VehicleStatus> statuses);

    /** An amount is recorded on a vehicle (Settings › Regional: the currency is then frozen). */
    boolean existsByOrganisationIdAndPurchasePriceIsNotNull(Long organisationId);

    boolean existsByOrganisationIdAndRepairThresholdIsNotNull(Long organisationId);
}
