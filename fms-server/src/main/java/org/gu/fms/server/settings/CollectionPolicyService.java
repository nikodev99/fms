package org.gu.fms.server.settings;

import org.gu.fms.domain.collection.CollectionPolicy;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.settings.api.CollectionPolicyForm;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Settings › Collections and recovery: rest days, objective, red threshold (desktop CollectionPolicyService). */
@Service
@Transactional(readOnly = true)
public class CollectionPolicyService extends SettingsFormService<CollectionPolicy, CollectionPolicyForm> {

    static final String REST_DAYS = "fleet.restDays";
    static final String OBJECTIVE = "collection.objectiveBp";
    static final String RED = "collection.redThresholdBp";

    public CollectionPolicyService(SettingsStore store, OrganizationService organisations, SettingsAccess access) {
        super(store, organisations, access);
    }

    @Override
    protected String name() {
        return "collectionPolicy";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.COLLECTION_POLICY;
    }

    @Override
    protected List<String> keys() {
        return List.of(REST_DAYS, OBJECTIVE, RED);
    }

    @Override
    protected CollectionPolicy read(SettingsStore.Snapshot s, OrganizationEntity org) {
        String days = s.values().containsKey(REST_DAYS) ? s.get(REST_DAYS) : "7";
        return new CollectionPolicy(parseDays(days),
                SettingsStore.percent(s.get(OBJECTIVE), CollectionPolicy.DEFAULT.objective()),
                SettingsStore.percent(s.get(RED), CollectionPolicy.DEFAULT.redThreshold()));
    }

    /** ISO day numbers, comma-separated (1 = Monday … 7 = Sunday), as on the desktop. */
    @Override
    protected Map<String, String> write(CollectionPolicy p) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(REST_DAYS, p.restDays().stream().sorted().map(d -> Integer.toString(d.getValue()))
                .collect(Collectors.joining(",")));
        values.put(OBJECTIVE, SettingsStore.text(p.objective()));
        values.put(RED, SettingsStore.text(p.redThreshold()));
        return values;
    }

    @Override
    protected CollectionPolicy fromForm(CollectionPolicyForm f, OrganizationEntity org) {
        Set<DayOfWeek> days = f.restDays() == null || f.restDays().isEmpty()
                ? EnumSet.noneOf(DayOfWeek.class) : EnumSet.copyOf(f.restDays());
        return new CollectionPolicy(days, Inputs.percent("objective", f.objective()),
                Inputs.percent("redThreshold", f.redThreshold()));
    }

    @Override
    protected CollectionPolicyForm toForm(CollectionPolicy p, long version, OrganizationEntity org) {
        return new CollectionPolicyForm(version, p.restDays().stream().sorted().toList(), Inputs.value(p.objective()),
                Inputs.value(p.redThreshold()));
    }

    @Override
    protected List<FieldError> validate(CollectionPolicy p, CollectionPolicy before, OrganizationEntity org) {
        return p.validate();
    }

    static Set<DayOfWeek> parseDays(String text) {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        if (text == null || text.isBlank()) {
            return days;
        }
        Arrays.stream(text.split(",")).map(String::strip).filter(s -> s.matches("[1-7]"))
                .forEach(s -> days.add(DayOfWeek.of(Integer.parseInt(s))));
        return days;
    }
}
