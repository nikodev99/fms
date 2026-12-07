package org.gu.fms.server.settings.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.List;

/**
 * GET/PUT /api/settings/collection-policy.
 *
 * @param restDays     no collection expected these days (MONDAY … SUNDAY)
 * @param objective    target collection rate, percent
 * @param redThreshold below this share of the expected amount the day is "not paid" (red), percent
 */
public record CollectionPolicyForm(Long version, List<DayOfWeek> restDays, BigDecimal objective,
                                   BigDecimal redThreshold) implements VersionedRequest {
}
