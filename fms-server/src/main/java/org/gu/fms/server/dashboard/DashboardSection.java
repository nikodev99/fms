package org.gu.fms.server.dashboard;

import org.gu.fms.server.account.Role;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Parts of the dashboard, by role (décision du 09/12/2026): the owner and the accountant see everything; the cashier
 * the cash desk, the collections and the accounts; the fleet manager the fleet, the alerts and the vehicles. The
 * server computes and sends only the parts of the member's role.
 */
public enum DashboardSection {
    /** The cash desk today: collections, daily points to validate, closings late. */
    TODAY,
    /** Collections of the month, per driver, and twelve months of collections. */
    COLLECTIONS,
    /** Operating result, cash flow, obligations, categories, twelve months of figures, recent transactions. */
    FINANCE,
    /** Balance of every account and the consolidated cash position. */
    ACCOUNTS,
    /** Vehicles in service and drivers. */
    FLEET,
    /** Contribution per vehicle. */
    VEHICLES,
    /** Alerts (read by the web app from the alerts endpoint). */
    ALERTS;

    public static Set<DashboardSection> of(Role role) {
        return switch (role) {
            case OWNER, ACCOUNTANT -> EnumSet.allOf(DashboardSection.class);
            case CASHIER -> EnumSet.of(TODAY, COLLECTIONS, ACCOUNTS);
            case FLEET_MANAGER -> EnumSet.of(FLEET, ALERTS, VEHICLES);
        };
    }

    /** In declaration order, for the view. */
    public static List<DashboardSection> ordered(Set<DashboardSection> sections) {
        return EnumSet.copyOf(sections).stream().toList();
    }
}
