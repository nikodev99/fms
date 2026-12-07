package org.gu.fms.server.settings.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

import java.math.BigDecimal;

/**
 * GET/PUT /api/settings/its.
 *
 * @param abatement  percent (CGI art. 116: 20 %)
 * @param minimumTax annual minimum, minor units (art. 116 G, 2: 1 200 F CFA)
 */
public record ItsSettingsForm(Long version, Boolean enabled, BigDecimal abatement, Long minimumTax,
                              String legalSource) implements VersionedRequest {
}
