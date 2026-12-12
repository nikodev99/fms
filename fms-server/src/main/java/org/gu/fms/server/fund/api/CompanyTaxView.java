package org.gu.fms.server.fund.api;

import org.gu.fms.domain.fund.TaxPeriodicity;

public record CompanyTaxView(long id, long version, String name, long amount, TaxPeriodicity periodicity,
                             boolean active, String notes) {
}
