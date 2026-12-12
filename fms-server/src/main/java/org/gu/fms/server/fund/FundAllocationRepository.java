package org.gu.fms.server.fund;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;

public interface FundAllocationRepository extends JpaRepository<FundAllocationEntity, Long> {

    boolean existsByOrganisationIdAndDateAndKindAndFirstOfDayTrue(Long organisationId, LocalDate date, String kind);
}
