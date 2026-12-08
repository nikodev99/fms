package org.gu.fms.server.settings;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.finance.ClosingFrequency;
import org.gu.fms.domain.finance.OperationsSettings;
import org.gu.fms.server.finance.TreasuryHistory;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.settings.api.OperationsForm;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Settings › Start and closings (desktop OperationsService, owner only). The start date may change while no closing
 * or opening entry exists, and never to a date after the first recorded operation; the closing frequency changes at
 * any time and applies to the following periods.
 */
@Service
@Transactional(readOnly = true)
public class OperationsSettingsService extends SettingsFormService<OperationsSettings, OperationsForm> {

    static final String START = "operations.startDate";
    static final String FREQUENCY = "closing.frequency";
    /** Message argument, as the desktop formats it. */
    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final TreasuryHistory treasury;

    public OperationsSettingsService(SettingsStore store, OrganizationService organisations, SettingsAccess access,
                                     TreasuryHistory treasury) {
        super(store, organisations, access);
        this.treasury = treasury;
    }

    /**
     * The start date is frozen once closings exist (desktop {@code startLocked}; opening entries and loan
     * instalments settled before the start will freeze it too when their modules come).
     */
    boolean startLocked(OrganizationEntity org) {
        return treasury.closingsExist(org);
    }

    /** First date carried by a recorded operation (transaction, collection, daily point, closing), or null. */
    LocalDate firstRecordDate(OrganizationEntity org) {
        return treasury.firstRecordDate(org);
    }

    /** The delivered accounts (and any account without movements) open at the start date. */
    @Override
    protected void afterWrite(OperationsSettings value, OperationsSettings before, OrganizationEntity org) {
        if (value.startDate() != null && !Objects.equals(value.startDate(), before.startDate())) {
            treasury.alignOpeningDates(org, value.startDate());
        }
    }

    @Override
    protected String name() {
        return "operations";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.OPERATIONS;
    }

    @Override
    protected List<String> keys() {
        return List.of(START, FREQUENCY);
    }

    @Override
    protected OperationsSettings read(SettingsStore.Snapshot s, OrganizationEntity org) {
        LocalDate start = s.get(START) == null ? null : LocalDate.parse(s.get(START));
        ClosingFrequency frequency = s.get(FREQUENCY) == null ? ClosingFrequency.DAY : ClosingFrequency.valueOf(s.get(FREQUENCY));
        return new OperationsSettings(start, frequency);
    }

    @Override
    protected Map<String, String> write(OperationsSettings o) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(START, o.startDate().toString());
        values.put(FREQUENCY, o.frequency().name());
        return values;
    }

    @Override
    protected OperationsSettings fromForm(OperationsForm f, OrganizationEntity org) {
        return new OperationsSettings(f.startDate(), f.frequency());
    }

    @Override
    protected OperationsForm toForm(OperationsSettings o, long version, OrganizationEntity org) {
        return new OperationsForm(version, o.startDate(), o.frequency(), o.started() && startLocked(org),
                firstRecordDate(org), organisations.today(org));
    }

    @Override
    protected List<FieldError> validate(OperationsSettings next, OperationsSettings current, OrganizationEntity org) {
        List<FieldError> errors = new ArrayList<>();
        if (next.startDate() == null) {
            errors.add(FieldError.of("startDate", "validation.required"));
        } else if (!Objects.equals(next.startDate(), current.startDate())) {
            if (next.startDate().isAfter(organisations.today(org))) {
                errors.add(FieldError.of("startDate", "validation.notInFuture"));
            }
            if (current.started() && startLocked(org)) {
                errors.add(FieldError.of("startDate", "operations.start.locked"));
            }
            LocalDate first = firstRecordDate(org);
            if (first != null && next.startDate().isAfter(first)) {
                errors.add(FieldError.of("startDate", "operations.start.afterRecords", first.format(DISPLAY_DATE)));
            }
        }
        if (next.frequency() == null) {
            errors.add(FieldError.of("frequency", "validation.required"));
        }
        return errors;
    }
}
