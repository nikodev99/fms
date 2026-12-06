package org.gu.fms.server.account;

/**
 * Role of a user in their organisation (instructions §11.2, team management). Only the owner exists until the
 * team-management slice; the other values are already accepted by the database so adding users needs no migration.
 */
public enum Role {
    /** Everything, including the subscription and its payment. One per organisation. */
    OWNER,
    FLEET_MANAGER,
    CASHIER,
    ACCOUNTANT;

    /** Spring Security authority name, used by {@code @PreAuthorize("hasRole('OWNER')")}. */
    public String authority() {
        return "ROLE_" + name();
    }
}
