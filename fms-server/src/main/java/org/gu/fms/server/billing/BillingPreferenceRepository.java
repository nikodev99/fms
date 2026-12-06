package org.gu.fms.server.billing;

import org.springframework.data.jpa.repository.JpaRepository;

/** {@code billing_preference}, id = organisation id. Writes happen after the organisation row is locked. */
public interface BillingPreferenceRepository extends JpaRepository<BillingPreferenceEntity, Long> {
}