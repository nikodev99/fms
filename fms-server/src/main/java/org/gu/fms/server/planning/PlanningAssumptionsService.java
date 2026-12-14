package org.gu.fms.server.planning;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.planning.Scenario;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.planning.api.PlanningAssumptionsForm;
import org.gu.fms.server.settings.SettingsAccess;
import org.gu.fms.server.settings.SettingsFormService;
import org.gu.fms.server.settings.SettingsSection;
import org.gu.fms.server.settings.SettingsStore;
import org.gu.fms.server.subscription.FmsFeatures;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Assumptions of the Premium scenarios (ADR SaaS-013): how much of the expected collections and of the usual costs
 * each scenario keeps. Defaults: prudent 85 % / 110 %, base 100 % / 100 %, optimistic 110 % / 95 % — the owner's
 * assumptions, editable, not market data.
 */
@Service
@Transactional(readOnly = true)
public class PlanningAssumptionsService
        extends SettingsFormService<Map<Scenario, Scenario.Assumptions>, PlanningAssumptionsForm> {

    public PlanningAssumptionsService(SettingsStore store, OrganizationService organisations, SettingsAccess access) {
        super(store, organisations, access);
    }

    private static String collections(Scenario s) {
        return "planning." + s.name() + ".collectionsBp";
    }

    private static String costs(Scenario s) {
        return "planning." + s.name() + ".costsBp";
    }

    @Override
    protected String name() {
        return "planning";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.PLANNING;
    }

    @Override
    protected List<String> keys() {
        List<String> keys = new ArrayList<>();
        for (Scenario s : Scenario.values()) {
            keys.add(collections(s));
            keys.add(costs(s));
        }
        return keys;
    }

    @Override
    protected Map<Scenario, Scenario.Assumptions> read(SettingsStore.Snapshot stored, OrganizationEntity org) {
        Map<Scenario, Scenario.Assumptions> result = new EnumMap<>(Scenario.class);
        for (Scenario s : Scenario.values()) {
            Scenario.Assumptions d = s.defaults();
            int c = (int) SettingsStore.longValue(stored.get(collections(s)), d.collectionsBp());
            int k = (int) SettingsStore.longValue(stored.get(costs(s)), d.costsBp());
            boolean valid = c >= 0 && c <= Scenario.MAX_BP && k >= 0 && k <= Scenario.MAX_BP;
            result.put(s, valid ? new Scenario.Assumptions(s, c, k) : d);
        }
        return result;
    }

    @Override
    protected Map<String, String> write(Map<Scenario, Scenario.Assumptions> value) {
        Map<String, String> values = new LinkedHashMap<>();
        value.forEach((s, a) -> {
            values.put(collections(s), Integer.toString(a.collectionsBp()));
            values.put(costs(s), Integer.toString(a.costsBp()));
        });
        return values;
    }

    @Override
    protected Map<Scenario, Scenario.Assumptions> fromForm(PlanningAssumptionsForm f, OrganizationEntity org) {
        List<FieldError> errors = new ArrayList<>();
        int pc = bp("prudentCollections", f.prudentCollections(), errors);
        int pk = bp("prudentCosts", f.prudentCosts(), errors);
        int bc = bp("baseCollections", f.baseCollections(), errors);
        int bk = bp("baseCosts", f.baseCosts(), errors);
        int oc = bp("optimisticCollections", f.optimisticCollections(), errors);
        int ok = bp("optimisticCosts", f.optimisticCosts(), errors);
        ValidationException.throwIfAny(errors);
        Map<Scenario, Scenario.Assumptions> result = new EnumMap<>(Scenario.class);
        result.put(Scenario.PRUDENT, new Scenario.Assumptions(Scenario.PRUDENT, pc, pk));
        result.put(Scenario.BASE, new Scenario.Assumptions(Scenario.BASE, bc, bk));
        result.put(Scenario.OPTIMISTIC, new Scenario.Assumptions(Scenario.OPTIMISTIC, oc, ok));
        return result;
    }

    /** Percent with at most 2 decimals, 0 to 300, as basis points. */
    private static int bp(String field, BigDecimal percent, List<FieldError> errors) {
        if (percent == null) {
            errors.add(FieldError.of(field, "validation.required"));
            return 0;
        }
        if (percent.signum() < 0 || percent.compareTo(BigDecimal.valueOf(Scenario.MAX_BP / 100)) > 0
                || percent.stripTrailingZeros().scale() > 2) {
            errors.add(FieldError.of(field, "planning.assumption.range"));
            return 0;
        }
        return percent.movePointRight(2).intValueExact();
    }

    @Override
    protected PlanningAssumptionsForm toForm(Map<Scenario, Scenario.Assumptions> v, long version,
                                             OrganizationEntity org) {
        return new PlanningAssumptionsForm(version, pct(v.get(Scenario.PRUDENT).collectionsBp()),
                pct(v.get(Scenario.PRUDENT).costsBp()), pct(v.get(Scenario.BASE).collectionsBp()),
                pct(v.get(Scenario.BASE).costsBp()), pct(v.get(Scenario.OPTIMISTIC).collectionsBp()),
                pct(v.get(Scenario.OPTIMISTIC).costsBp()));
    }

    private static BigDecimal pct(int bp) {
        return BigDecimal.valueOf(bp, 2);
    }

    @Override
    protected void authorize(Map<Scenario, Scenario.Assumptions> value, Map<Scenario, Scenario.Assumptions> before) {
        access.requireFeature(FmsFeatures.ADVANCED_FORECASTING);
    }
}
