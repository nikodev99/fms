package org.gu.fms.server.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Desktop ADR-004 §7: an unpaid instalment past due blocks; one due within the delay warns. */
class InstalmentAlertTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 8);

    @Test
    void pastDueIsCritical() {
        assertEquals(AppAlert.Severity.CRITICAL, TreasuryAlerts.instalmentSeverity(TODAY.minusDays(1), TODAY, 7));
    }

    @Test
    void dueTodayOrWithinTheDelayWarns() {
        assertEquals(AppAlert.Severity.WARNING, TreasuryAlerts.instalmentSeverity(TODAY, TODAY, 7));
        assertEquals(AppAlert.Severity.WARNING, TreasuryAlerts.instalmentSeverity(TODAY.plusDays(7), TODAY, 7));
    }

    @Test
    void laterSaysNothing() {
        assertNull(TreasuryAlerts.instalmentSeverity(TODAY.plusDays(8), TODAY, 7));
        assertNull(TreasuryAlerts.instalmentSeverity(TODAY.plusDays(1), TODAY, 0));
    }
}
