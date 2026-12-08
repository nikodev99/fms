package org.gu.fms.server.driver;

import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;

/** Every query is scoped by organisation. */
public interface DriverRepository extends TenantRepository<DriverEntity> {
    List<DriverEntity> findByOrganisationIdOrderByLastNameAscFirstNameAsc(Long organisationId);

    /** Amounts recorded on drivers (Settings › Regional freezes the currency). */
    boolean existsByOrganisationIdAndFixedSalaryIsNotNull(Long organisationId);

    boolean existsByOrganisationIdAndDailyTargetIsNotNull(Long organisationId);

    boolean existsByOrganisationIdAndDepositAgreedIsNotNull(Long organisationId);
}
