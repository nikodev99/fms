package org.gu.fms.server.report;

import java.time.LocalDate;
import java.time.YearMonth;

import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.server.report.api.ReportViews;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Parameters of the Standard reports and the year-on-year changes. */
class ReportInputsTest {

    @Test
    void changeIsInBasisPointsOfThePreviousFigure() {
        assertEquals(1_250L, ReportViews.Changes.change(1_125_000, 1_000_000));
        assertEquals(-10_000L, ReportViews.Changes.change(0, 145_000));
        // a loss that shrinks is an improvement: measured against the absolute previous figure
        assertEquals(5_000L, ReportViews.Changes.change(-50_000, -100_000));
        assertNull(ReportViews.Changes.change(10, 0));
    }

    @Test
    void monthsAndDatesAreValidatedNotThrownAsServerErrors() {
        assertEquals(YearMonth.of(2026, 12), ReportService.month("month", " 2026-12 "));
        assertEquals(LocalDate.of(2026, 12, 31), ReportService.date("to", "2026-12-31"));
        assertEquals("validation.month", assertThrows(ValidationException.class,
                () -> ReportService.month("month", "12/2026")).errors().getFirst().messageKey());
        assertEquals("validation.required", assertThrows(ValidationException.class,
                () -> ReportService.date("from", "")).errors().getFirst().messageKey());
    }
}
