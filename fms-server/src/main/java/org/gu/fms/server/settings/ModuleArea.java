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
    TREASURY_CONTROL(Role.OWNER),
    /**
     * Payroll (decision of 08/12/2026, ADR SaaS-007): preparing, recomputing and adjusting draft payslips. Salaries
     * are personal data: unlike the other areas, only these roles READ the payslips too.
     */
    PAYROLL(Role.OWNER, Role.ACCOUNTANT),
    /** What fixes or pays a payslip, owner only as on the desktop: validation, payment, cancellation, reversal. */
    PAYROLL_CONTROL(Role.OWNER),
    /**
     * Loans: recording a loan and its schedule, correcting it before the first payment. Paying an instalment is
     * {@link #TREASURY}; cancelling a loan, reversing a payment and the opening entries are {@link #TREASURY_CONTROL}.
     */
    LOANS(Role.OWNER, Role.ACCOUNTANT),
    /**
     * Funds (GL, ADR SaaS-009) and the Standard reports: they show what the owner may withdraw, so only these roles
     * READ them. Moving money between funds and choosing the categories they pay is {@link #TREASURY_CONTROL}.
     */
    FUNDS(Role.OWNER, Role.ACCOUNTANT);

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