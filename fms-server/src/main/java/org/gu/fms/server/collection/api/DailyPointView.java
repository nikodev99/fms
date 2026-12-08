package org.gu.fms.server.collection.api;

import java.time.LocalDate;
import java.util.List;

/**
 * A day's daily point.
 *
 * @param covered  the start date is chosen and reached (otherwise nothing is expected)
 * @param restDay  rest day of the fleet: nothing expected, collections received still count
 * @param pending  drivers not pointed yet
 * @param canValidate the member may validate (cash desk) and the day is not in the future
 */
public record DailyPointView(LocalDate date, boolean covered, boolean restDay, List<PointRowView> rows, int pending,
                             long expected, long received, long difference, boolean canValidate, String currency) {
}
