package org.gu.fms.server.allocation;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;
import org.gu.fms.domain.allocation.AllocationRule;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AllocationPlanRulesTest {

    private static AllocationRule rule(AllocationBasis basis, boolean active) {
        boolean pct = basis.isPercentage();
        return new AllocationRule(1L, 0, "Entretien", AllocationPurpose.MAINTENANCE, basis,
                pct ? Percent.of("15") : null, pct ? null : Money.of(5_000, CurrencyUnit.XAF), active,
                "15 % des versements");
    }

    @Test
    void basicBasesNeedNoFeature() {
        assertFalse(AllocationPlanRules.needsAdvanced(rule(AllocationBasis.COLLECTIONS_PERCENT, true), null));
        assertFalse(AllocationPlanRules.needsAdvanced(rule(AllocationBasis.FIXED_MONTHLY, true), null));
    }

    @Test
    void advancedBasesNeedTheFeature() {
        assertTrue(AllocationPlanRules.needsAdvanced(rule(AllocationBasis.NET_COLLECTIONS_PERCENT, true), null));
        assertTrue(AllocationPlanRules.needsAdvanced(rule(AllocationBasis.FIXED_MONTHLY_PER_VEHICLE, true), null));
        assertTrue(AllocationPlanRules.needsAdvanced(rule(AllocationBasis.PER_KM, true), null));
    }

    @Test
    void anAdvancedRuleCanAlwaysBeSwitchedOff() {
        AllocationRule before = rule(AllocationBasis.PER_KM, true);
        assertFalse(AllocationPlanRules.needsAdvanced(rule(AllocationBasis.PER_KM, false), before));
    }

    @Test
    void switchingOffAndChangingSomethingElseNeedsTheFeature() {
        AllocationRule before = rule(AllocationBasis.PER_KM, true);
        AllocationRule next = new AllocationRule(1L, 0, "Autre nom", AllocationPurpose.MAINTENANCE,
                AllocationBasis.PER_KM, null, Money.of(5_000, CurrencyUnit.XAF), false, "15 % des versements");
        assertTrue(AllocationPlanRules.needsAdvanced(next, before));
    }

    @Test
    void reactivatingAnAdvancedRuleNeedsTheFeature() {
        AllocationRule before = rule(AllocationBasis.PER_KM, false);
        assertTrue(AllocationPlanRules.needsAdvanced(rule(AllocationBasis.PER_KM, true), before));
    }
}
