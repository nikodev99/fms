package org.gu.fms.server.settings;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rest days are stored as on the desktop: ISO numbers, comma-separated. */
class CollectionPolicyServiceTest {

    @Test
    void parsesIsoDayNumbers() {
        assertEquals(EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), CollectionPolicyService.parseDays("6, 7"));
    }

    @Test
    void emptyTextMeansNoRestDay() {
        assertTrue(CollectionPolicyService.parseDays("").isEmpty());
        assertTrue(CollectionPolicyService.parseDays(null).isEmpty());
    }

    @Test
    void ignoresAnythingButOneToSeven() {
        assertEquals(EnumSet.of(DayOfWeek.MONDAY), CollectionPolicyService.parseDays("0,1,8,x"));
    }
}
