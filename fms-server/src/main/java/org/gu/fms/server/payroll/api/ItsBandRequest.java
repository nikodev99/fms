package org.gu.fms.server.payroll.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Body of POST /api/its-bands and PUT /api/its-bands/{id}. Exactly one of {@code rate} and {@code fixedAmount}.
 *
 * @param upTo        upper limit included, per part and per year, minor units; null = last band, no limit
 * @param rate        percent on the slice of the band
 * @param fixedAmount flat amount due as soon as the slice is positive (first band: 1 200 F CFA), minor units
 */
public record ItsBandRequest(Long version, LocalDate effectiveFrom, Long upTo, BigDecimal rate, Long fixedAmount)
        implements VersionedRequest {
}
