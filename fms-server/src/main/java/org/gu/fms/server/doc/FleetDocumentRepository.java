package org.gu.fms.server.doc;

import org.gu.fms.domain.document.DocumentType.DocumentSubject;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** Every query is scoped by organisation. */
public interface FleetDocumentRepository extends TenantRepository<FleetDocumentEntity> {

    List<FleetDocumentEntity> findByOrganisationIdAndSupersededFalse(Long organisationId);

    /** Current document of an owner for a type (vehicle or driver, by subject). */
    @Query("select d from FleetDocumentEntity d where d.organisationId = :org and d.typeId = :typeId"
            + " and d.superseded = false and (d.vehicleId = :ownerId or d.driverId = :ownerId)"
            + " and d.subject = :subject")
    Optional<FleetDocumentEntity> findCurrent(@Param("org") long organisationId, @Param("typeId") long typeId,
                                              @Param("subject") DocumentSubject subject,
                                              @Param("ownerId") long ownerId);

    /** History of an owner for a type, newest first. */
    @Query("select d from FleetDocumentEntity d where d.organisationId = :org and d.typeId = :typeId"
            + " and d.subject = :subject and (d.vehicleId = :ownerId or d.driverId = :ownerId)"
            + " order by d.createdAt desc, d.id desc")
    List<FleetDocumentEntity> history(@Param("org") long organisationId, @Param("typeId") long typeId,
                                      @Param("subject") DocumentSubject subject,
                                      @Param("ownerId") long ownerId);
}
