package org.gu.fms.server.settings;

import org.gu.fms.server.account.Role;

import java.util.EnumSet;
import java.util.Set;

/**
 * Modules and the roles that may CHANGE their data (decision of 07/12/2026, ADR SaaS-005: fixed rights in every plan,
 * adjustable rights come with Standard). Every member can READ them. A critical alert only blocks a member who can
 * fix it, as on the desktop where a user without access to the module concerned is not blocked.
 */
public enum ModuleArea implements EditArea {
    /** Vehicles, drivers and assignments, maintenance plans and interventions, documents and their files. */
    FLEET(Role.OWNER, Role.FLEET_MANAGER),

    /**
     * Cash desk (decision of 08/12/2026, ADR SaaS-006): driver collections and credit notes, daily points, closings
     * of the cash periods.
     */
    CASH(Role.OWNER, Role.CASHIER),

    /** Direct transactions, internal transfers and payment of interventions. */
    TREASURY(Role.OWNER, Role.CASHIER, Role.ACCOUNTANT),

    /**
     * What undoes or rewrites the treasury, owner only as on the desktop ({@code requireOwner}): accounts (creation,
     * opening balance), reversal of a transaction or a transfer, reopening of a closing, manual adjustment of a
     * driver account.
     */
    TREASURY_CONTROL(Role.OWNER);

    private final Set<Role> editors;

    ModuleArea(Role first, Role... others) {
        this.editors = EnumSet.of(first, others);
    }

    @Override
    public boolean editableBy(Role role) {
        return role != null && editors.contains(role);
    }

    public Set<Role> editors() {
        return EnumSet.copyOf(editors);
    }
}
