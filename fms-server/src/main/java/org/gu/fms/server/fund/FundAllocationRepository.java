package org.gu.fms.server.fund;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface FundAllocationRepository extends JpaRepository<FundAllocationEntity, Long> {

    boolean existsByOrganisationIdAndDateAndKindAndFirstOfDayTrue(Long organisationId, LocalDate date, String kind);

    /** Last day whose fixed dues were created (the first validation of a day creates them, with the days missed). */
    @Query(nativeQuery = true, value = "select max(allocation_date) from fund_allocation"
            + " where organisation_id = :org and kind = 'DAY' and first_of_day")
    LocalDate lastFixedDay(@Param("org") long organisationId);
}
