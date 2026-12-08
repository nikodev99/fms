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
    FLEET(Role.OWNER, Role.FLEET_MANAGER);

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
