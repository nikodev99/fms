package org.gu.fms.server.allocation;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;
import org.gu.fms.domain.allocation.AllocationRule;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Which provision rules need the {@code advanced_provisions} feature (SaaS only: the desktop has every basis, the
 * Excel edition the Basic ones). Decision of 06/12/2026:
 * <ul>
 *   <li>Basic: % of collections, fixed amount per month;</li>
 *   <li>Standard and above: % after driver pay, fixed amount per vehicle, amount per km.</li>
 * </ul>
 * After a downgrade, an existing advanced rule stays and keeps counting in the reports; its owner may still
 * deactivate it (and change nothing else), so a provision can always be stopped.
 */
public final class AllocationPlanRules {

    public static final Set<AllocationBasis> ADVANCED_BASES = EnumSet.of(
            AllocationBasis.NET_COLLECTIONS_PERCENT,
            AllocationBasis.FIXED_MONTHLY_PER_VEHICLE,
            AllocationBasis.PER_KM);

    /**
     * Purposes the SaaS now computes itself (ADR SaaS-010, every plan): driver pay and employer charges (Salaries and
     * Taxes, from the payroll settings), taxes (company taxes), loan repayments (the schedules). A rule for them would
     * count them twice: it cannot be active. The desktop keeps them (no computed envelopes there).
     */
    public static final Set<AllocationPurpose> COMPUTED_PURPOSES = EnumSet.of(AllocationPurpose.DRIVER_PAY,
            AllocationPurpose.PAYROLL_CHARGES, AllocationPurpose.TAXES, AllocationPurpose.LOAN_REPAYMENT);

    private AllocationPlanRules() {
    }

    public static boolean isAdvanced(AllocationBasis basis) {
        return basis != null && ADVANCED_BASES.contains(basis);
    }

    /**
     * True if saving {@code next} (over {@code before}, null for a creation) needs the advanced feature.
     */
    public static boolean needsAdvanced(AllocationRule next, AllocationRule before) {
        return isAdvanced(next.basis()) && !deactivationOnly(next, before);
    }

    /** The change only switches an active rule off. */
    static boolean deactivationOnly(AllocationRule next, AllocationRule before) {
        return before != null && before.active() && !next.active()
                && Objects.equals(before.name(), next.name())
                && before.purpose() == next.purpose()
                && before.basis() == next.basis()
                && Objects.equals(before.rate(), next.rate())
                && Objects.equals(before.amount(), next.amount())
                && Objects.equals(before.method(), next.method());
    }
}
