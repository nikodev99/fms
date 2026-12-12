package org.gu.fms.server.fund.api;

import org.gu.fms.domain.fund.TaxPeriodicity;
import org.gu.fms.server.platform.crud.VersionedRequest;

/** Body of POST /api/company-taxes and PUT /api/company-taxes/{id}; amount in minor units, per period. */
public record CompanyTaxRequest(Long version, String name, Long amount, TaxPeriodicity periodicity, Boolean active,
                                String notes) implements VersionedRequest {
}
