package org.gu.fms.server.settings.api;

import org.gu.fms.domain.finance.ClosingFrequency;
import org.gu.fms.server.platform.crud.VersionedRequest;

import java.time.LocalDate;

/**
 * GET/PUT /api/settings/operations. The last three fields are information for the screen; a PUT ignores them (boxed: a PUT leaves them
 * out, and Jackson 3 refuses a missing primitive).
 *
 * @param startLocked     the start date can no longer change (closings or opening entries exist)
 * @param firstRecordDate the start date cannot be after this date (first recorded operation); null = none
 * @param today           today in the organisation's time zone (the start date cannot be later)
 */
public record OperationsForm(Long version, LocalDate startDate, ClosingFrequency frequency, Boolean startLocked,
                             LocalDate firstRecordDate, LocalDate today) implements VersionedRequest {
}
