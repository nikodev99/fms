package org.gu.fms.server.settings;

import org.gu.fms.server.account.Role;

import java.util.EnumSet;
import java.util.Set;

/**
 * Sections of Settings and the roles that may CHANGE them (decision of 06/12/2026: the four roles exist in every
 * plan with fixed rights; adjustable rights come with Standard). Every member can READ every section: the other
 * modules need these values (categories, document types...).
 *
 * The desktop's owner-only rule for the start date is kept (OPERATIONS). The cashier changes no setting.
 */
public enum SettingsSection implements EditArea {
    /** Start date and closing frequency (desktop: owner only). */
    OPERATIONS(Role.OWNER),
    /** Company identity printed on documents, logo. */
    COMPANY(Role.OWNER),
    /** Country, currency, time zone. */
    REGIONAL(Role.OWNER),
    /** Sign-out after inactivity, for every member (decision of 07/12/2026: the owner sets it). */
    SECURITY(Role.OWNER),
    /** Vehicle categories, document types, maintenance types, thresholds and alert delays. */
    FLEET(Role.OWNER, Role.FLEET_MANAGER),
    /** Rest days, collection objective and red threshold (drive what drivers are expected to pay). */
    COLLECTION_POLICY(Role.OWNER),
    /** Transaction categories. */
    TRANSACTION_CATEGORIES(Role.OWNER, Role.ACCOUNTANT),
    /** Contributions, ITS, payroll recoveries. */
    PAYROLL(Role.OWNER, Role.ACCOUNTANT),
    /** Provision rules. */
    PROVISIONS(Role.OWNER, Role.ACCOUNTANT),
    /** How the envelopes are filled: whether the loans are funded by the collections (ADR SaaS-013, owner). */
    FUNDS(Role.OWNER),
    /** Assumptions of the Premium planning scenarios (ADR SaaS-013). */
    PLANNING(Role.OWNER, Role.ACCOUNTANT);

    private final Set<Role> editors;

    SettingsSection(Role first, Role... others) {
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
