package org.gu.fms.server.settings;

import org.gu.fms.server.account.Role;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Decision of 07/12/2026 (ADR SaaS-005): the fleet's data is changed by the owner and the fleet manager only. */
class ModuleAreaTest {

    @Test
    void ownerAndFleetManagerChangeTheFleet() {
        assertEquals(EnumSet.of(Role.OWNER, Role.FLEET_MANAGER), ModuleArea.FLEET.editors());
        assertTrue(ModuleArea.FLEET.editableBy(Role.OWNER));
        assertTrue(ModuleArea.FLEET.editableBy(Role.FLEET_MANAGER));
    }

    @Test
    void cashierAndAccountantOnlyRead() {
        assertFalse(ModuleArea.FLEET.editableBy(Role.CASHIER));
        assertFalse(ModuleArea.FLEET.editableBy(Role.ACCOUNTANT));
        assertFalse(ModuleArea.FLEET.editableBy(null));
    }

    @Test
    void cashDeskIsTheCashierAndTheOwner() {
        assertEquals(EnumSet.of(Role.OWNER, Role.CASHIER), ModuleArea.CASH.editors());
        assertFalse(ModuleArea.CASH.editableBy(Role.ACCOUNTANT));
        assertFalse(ModuleArea.CASH.editableBy(Role.FLEET_MANAGER));
    }

    @Test
    void transactionsAndTransfersAlsoForTheAccountant() {
        assertEquals(EnumSet.of(Role.OWNER, Role.CASHIER, Role.ACCOUNTANT), ModuleArea.TREASURY.editors());
        assertFalse(ModuleArea.TREASURY.editableBy(Role.FLEET_MANAGER));
    }

    @Test
    void reversalsReopeningAndAccountsAreTheOwners() {
        assertEquals(EnumSet.of(Role.OWNER), ModuleArea.TREASURY_CONTROL.editors());
    }
}
