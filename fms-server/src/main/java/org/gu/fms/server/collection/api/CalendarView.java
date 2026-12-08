package org.gu.fms.server.collection.api;

import org.gu.fms.domain.collection.CollectionCalendar;

import java.time.LocalDate;
import java.util.List;

/**
 * Collection calendar of a period (rows per driver, cells per day) and its indicators, computed by the shared
 * {@link CollectionCalendar}.
 *
 * @param objectiveBp    recovery objective (Settings › Collections), basis points
 * @param redThresholdBp below this share of the expected amount a day is "missed"
 */
public record CalendarView(LocalDate from, LocalDate to, List<CollectionCalendar.DriverRow> rows,
                           CollectionCalendar.Summary summary, long objectiveBp, long redThresholdBp,
                           String currency) {
}
