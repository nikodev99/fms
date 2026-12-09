package org.gu.fms.server.collection;

import org.gu.fms.domain.collection.DriverBalance;
import org.gu.fms.domain.collection.DriverLedgerEntry;
import org.gu.fms.domain.collection.LedgerRubric;
import org.gu.fms.domain.collection.LedgerSource;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Driver accounts (desktop DriverLedgerService): shortages, advances, other debts. Movements come from the daily
 * point, regularisations, advances and payroll; insert only.
 */
@Service
@Transactional(readOnly = true)
public class DriverLedgerService {

    static final String AUDIT_TYPE = "driver_ledger";

    private final DriverLedgerRepository entries;
    private final CurrentUser currentUser;
    private final AuditLog audit;
    private final Clock clock;

    public DriverLedgerService(DriverLedgerRepository entries, CurrentUser currentUser, AuditLog audit, Clock clock) {
        this.entries = entries;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
    }

    /** Balances per driver (a driver without movements is absent). */
    public Map<Long, DriverBalance> balances(OrganizationEntity org) {
        CurrencyUnit currency = org.currencyUnit();
        Map<Long, long[]> sums = new HashMap<>();
        for (Object[] row : entries.balances(org.getId())) {
            long driver = ((Number) row[0]).longValue();
            LedgerRubric rubric = LedgerRubric.valueOf((String) row[1]);
            sums.computeIfAbsent(driver, k -> new long[3])[rubric.ordinal()] += ((Number) row[2]).longValue();
        }
        Map<Long, DriverBalance> result = new LinkedHashMap<>();
        sums.forEach((driver, s) -> result.put(driver, new DriverBalance(driver, Money.of(s[0], currency),
                Money.of(s[1], currency), Money.of(s[2], currency))));
        return result;
    }

    /** Balance of one driver (zero without movements). */
    public DriverBalance balance(OrganizationEntity org, long driverId) {
        DriverBalance b = balances(org).get(driverId);
        Money zero = Money.zero(org.currencyUnit());
        return b != null ? b : new DriverBalance(driverId, zero, zero, zero);
    }

    /**
     * Cancels the movements of an origin (a cancelled payslip, a reversed advance): an opposite movement each, dated
     * {@code date}, same origin. Movements already cancelled this way balance out and are left alone.
     */
    @Transactional
    public void reverseBySource(OrganizationEntity org, LedgerSource source, long sourceId, LocalDate date,
                                String label) {
        Map<String, Long> net = new LinkedHashMap<>();
        Map<String, DriverLedgerEntity> sample = new LinkedHashMap<>();
        for (DriverLedgerEntity e : entries.findByOrganisationIdAndSourceAndSourceIdOrderByIdAsc(org.getId(), source,
                sourceId)) {
            String key = e.getDriverId() + ":" + e.getRubric();
            net.merge(key, e.getAmount(), Long::sum);
            sample.putIfAbsent(key, e);
        }
        net.forEach((key, amount) -> {
            DriverLedgerEntity e = sample.get(key);
            post(org, e.getDriverId(), date, e.getRubric(), -amount, source, sourceId, label);
        });
    }

    public List<DriverLedgerEntity> movements(OrganizationEntity org, long driverId) {
        return entries.findByOrganisationIdAndDriverIdOrderByDateDescIdDesc(org.getId(), driverId);
    }

    /** Movement produced by a module, in the caller's transaction. A zero amount writes nothing. */
    @Transactional
    public DriverLedgerEntity post(OrganizationEntity org, long driverId, LocalDate date, LedgerRubric rubric,
                                   long signedMinor, LedgerSource source, Long sourceId, String label) {
        if (signedMinor == 0) {
            return null;
        }
        DriverLedgerEntry entry = new DriverLedgerEntry(null, 0, date, clock.instant(), driverId, rubric,
                Money.of(signedMinor, org.currencyUnit()), source, sourceId, label, currentUser.name());
        DriverLedgerEntity saved = entries.saveAndFlush(new DriverLedgerEntity(org.getId(), entry));
        audit.created(AUDIT_TYPE, saved.getId(), snapshot(saved));
        return saved;
    }

    static Map<String, Object> snapshot(DriverLedgerEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("date", e.getDate().toString());
        m.put("driverId", e.getDriverId());
        m.put("rubric", e.getRubric().name());
        m.put("amount", e.getAmount());
        m.put("source", e.getSource().name());
        m.put("sourceId", e.getSourceId());
        m.put("label", e.getLabel());
        m.put("userName", e.getUserName());
        return m;
    }
}
