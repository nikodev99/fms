package org.gu.fms.server.settings.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

/**
 * GET/PUT /api/settings/company. {@code hasLogo} is information; the logo has its own endpoints
 * (PUT/DELETE/GET /api/settings/company/logo).
 *
 * @param rccm Registre du commerce et du crédit mobilier
 * @param niu  numéro d'identification unique (tax)
 */
public record CompanyForm(Long version, String name, String legalForm, String rccm, String niu, String address,
                          String city, String phone, String email, Boolean hasLogo) implements VersionedRequest {
}
