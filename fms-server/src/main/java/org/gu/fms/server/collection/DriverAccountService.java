package org.gu.fms.server.collection;

import org.gu.fms.domain.collection.DriverBalance;
import org.gu.fms.domain.collection.DriverLedgerEntry;
import org.gu.fms.domain.collection.LedgerRules;
import org.gu.fms.domain.collection.LedgerSource;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.server.collection.api.AdjustmentRequest;
import org.gu.fms.server.collection.api.DriverAccountView;
import org.gu.fms.server.collection.api.DriverAccountsView;
import org.gu.fms.server.collection.api.DriverLedgerView;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Driver accounts screen (desktop DriverAccountService): every driver not gone, and gone drivers who still owe
 * something or have a credit. Movements go through {@link DriverLedgerService}; a manual adjustment is the owner's.
 */
@Service
@Transactional(readOnly = true)
public class DriverAccountService {

    private final DriverRepository drivers;
    private final DriverLedgerService ledger;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final Clock clock;

    public DriverAccountService(DriverRepository drivers, DriverLedgerService ledger, OrganizationService organisations,
                                SettingsAccess access, Clock clock) {
        this.drivers = drivers;
        this.ledger = ledger;
        this.organisations = organisations;
        this.access = access;
        this.clock = clock;
    }

    public DriverAccountsView list() {
        OrganizationEntity org = organisations.current();
        Map<Long, DriverBalance> balances = ledger.balances(org);
        List<DriverAccountView> rows = new ArrayList<>();
        for (DriverEntity d : drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId())) {
            DriverBalance b = balances.getOrDefault(d.getId(), DriverBalance.zero(d.getId(), org.currencyUnit()));
            if (d.getStatus() != Driver.DriverStatus.LEFT || !b.totalDue().isZero() || !b.credit().isZero()) {
                rows.add(view(d, b, org));
            }
        }
        long totalDue = rows.stream().mapToLong(DriverAccountView::totalDue).sum();
        int debtors = (int) rows.stream().filter(r -> r.totalDue() > 0).count();
        return new DriverAccountsView(rows, totalDue, debtors, org.getCurrency());
    }

    public List<DriverLedgerView> movements(long driverId) {
        OrganizationEntity org = organisations.current();
        drivers.findByIdAndOrganisationId(driverId, org.getId()).orElseThrow(() -> new NotFoundException("driver", driverId));
        return ledger.movements(org, driverId).stream()
                .map(e -> new DriverLedgerView(e.getId(), e.getDate(), e.getRecordedAt(), e.getRubric(), e.getAmount(),
                        e.getSource(), e.getSourceId(), e.getLabel(), e.getUserName()))
                .toList();
    }

    /** Manual adjustment (owner): debt noted, discount granted, shortage corrected. */
    @Transactional
    public DriverAccountView adjust(long driverId, AdjustmentRequest r) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        OrganizationEntity org = organisations.current();
        DriverEntity driver = drivers.findByIdAndOrganisationId(driverId, org.getId())
                .orElseThrow(() -> new NotFoundException("driver", driverId));
        DriverLedgerEntry input = new DriverLedgerEntry(null, 0, r.date(), clock.instant(), driverId, r.rubric(),
                Inputs.money(r.amount(), org.currencyUnit()), LedgerSource.MANUAL, null, TextRules.normalize(r.label()),
                null);
        List<FieldError> errors = new ArrayList<>(LedgerRules.validateManual(input, organisations.today(org)));
        ValidationException.throwIfAny(errors);
        ledger.post(org, driverId, input.date(), input.rubric(), input.amount().minor(), LedgerSource.MANUAL, null,
                input.label());
        DriverBalance b = ledger.balances(org).getOrDefault(driverId, DriverBalance.zero(driverId, org.currencyUnit()));
        return view(driver, b, org);
    }

    private static DriverAccountView view(DriverEntity d, DriverBalance b, OrganizationEntity org) {
        return new DriverAccountView(d.getId(), d.displayName(), d.getStatus(), b.shortage().minor(),
                b.advance().minor(), b.otherDebt().minor(), b.totalDue().minor(), b.credit().minor(), org.getCurrency());
    }
}
