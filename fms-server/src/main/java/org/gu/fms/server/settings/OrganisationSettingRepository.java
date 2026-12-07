package org.gu.fms.server.settings;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface OrganisationSettingRepository
        extends JpaRepository<OrganisationSettingEntity, OrganisationSettingEntity.Key> {

    List<OrganisationSettingEntity> findByIdOrganisationIdAndIdKeyIn(Long organisationId, Collection<String> keys);
}
