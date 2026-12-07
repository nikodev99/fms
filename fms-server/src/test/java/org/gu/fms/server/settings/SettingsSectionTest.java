package org.gu.fms.server.settings;

import org.gu.fms.server.account.Role;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The fixed rights of the four roles (decision of 06/12/2026), written out so a change is deliberate. */
class SettingsSectionTest {

    @Test
    void theOwnerChangesEverything() {
        for (SettingsSection s : SettingsSection.values()) {
            assertTrue(s.editableBy(Role.OWNER), s.name());
        }
    }

    @Test
    void theCashierChangesNothing() {
        for (SettingsSection s : SettingsSection.values()) {
            assertFalse(s.editableBy(Role.CASHIER), s.name());
        }
    }

    @Test
    void fleetManagerAndAccountantHaveTheirSections() {
        assertEquals(EnumSet.of(Role.OWNER, Role.FLEET_MANAGER), SettingsSection.FLEET.editors());
        assertEquals(EnumSet.of(Role.OWNER, Role.ACCOUNTANT), SettingsSection.PAYROLL.editors());
        assertEquals(EnumSet.of(Role.OWNER, Role.ACCOUNTANT), SettingsSection.PROVISIONS.editors());
        assertEquals(EnumSet.of(Role.OWNER, Role.ACCOUNTANT), SettingsSection.TRANSACTION_CATEGORIES.editors());
    }

    @Test
    void startDateCompanyRegionSecurityAndCollectionsAreOwnerOnly() {
        for (SettingsSection s : EnumSet.of(SettingsSection.OPERATIONS, SettingsSection.COMPANY,
                SettingsSection.REGIONAL, SettingsSection.SECURITY, SettingsSection.COLLECTION_POLICY)) {
            assertEquals(EnumSet.of(Role.OWNER), s.editors(), s.name());
        }
    }

    @Test
    void noRoleMeansNoRight() {
        assertFalse(SettingsSection.FLEET.editableBy(null));
    }
}
