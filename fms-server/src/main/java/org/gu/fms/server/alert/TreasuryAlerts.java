package org.gu.fms.server.alert;

import org.gu.fms.domain.finance.OperationsSettings;
import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.domain.loan.InstalmentStatus;
import org.gu.fms.domain.loan.LoanStatus;
import org.gu.fms.domain.maintenance.MaintenanceEvent.*;
import org.gu.fms.server.collection.DailyPointService;
import org.gu.fms.server.finance.ClosingService;
import org.gu.fms.server.finance.FinancialTransactionRepository;
import org.gu.fms.server.loan.LoanEntity;
import org.gu.fms.server.loan.LoanInstalmentEntity;
import org.gu.fms.server.loan.LoanInstalmentRepository;
import org.gu.fms.server.loan.LoanRepository;
import org.gu.fms.server.main.MaintenanceEventEntity;
import org.gu.fms.server.main.MaintenanceEventRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.settings.EditArea;
import org.gu.fms.server.settings.FleetPreferencesService;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.OperationsSettingsService;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Alerts of the treasury modules, the SaaS twin of the desktop AlertService's {@code unpaidMaintenance},
 * {@code dailyPoints} and {@code closings}:
 * <ul>
 *   <li>every intervention is paid: a warning as soon as it is recorded, critical (blocking) 24 hours later;</li>
 *   <li>daily points not validated over the last 7 days (before today): warning;</li>
 *   <li>closing periods ended and not closed, per account: warning;</li>
 *   <li>loan instalments (ADR SaaS-007, desktop ADR-004 §7): past due and unpaid, critical (blocking); due within
 *       the delay of Settings › Fleet, warning.</li>
 * </ul>
 */
@Component
@Transactional(readOnly = true)
public class TreasuryAlerts {

    static final int POINT_LOOKBACK_DAYS = 7;
    static final Duration PAYMENT_DELAY = Duration.ofHours(24);

    /** An alert before the role checks (AlertService adds who can fix and who is blocked). */
    record Raw(String key, AppAlert.Severity severity, AppAlert.Kind kind, String route, EditArea area,
               String titleKey, List<Object> titleArgs, String detailKey, List<Object> detailArgs, Long vehicleId,
               LocalDate date) {
    }

    private final MaintenanceEventRepository events;
    private final FinancialTransactionRepository transactions;
    private final VehicleRepository vehicles;
    private final DailyPointService points;
    private final ClosingService closings;
    private final OperationsSettingsService operations;
    private final OrganizationService organisations;
    private final LoanRepository loans;
    private final LoanInstalmentRepository instalments;
    private final FleetPreferencesService preferences;
    private final Clock clock;

    public TreasuryAlerts(MaintenanceEventRepository events, FinancialTransactionRepository transactions,
                          VehicleRepository vehicles, DailyPointService points, ClosingService closings,
                          OperationsSettingsService operations, OrganizationService organisations,
                          LoanRepository loans, LoanInstalmentRepository instalments,
                          FleetPreferencesService preferences, Clock clock) {
        this.events = events;
        this.transactions = transactions;
        this.vehicles = vehicles;
        this.points = points;
        this.closings = closings;
        this.operations = operations;
        this.organisations = organisations;
        this.loans = loans;
        this.instalments = instalments;
        this.preferences = preferences;
        this.clock = clock;
    }

    public List<Raw> collect() {
        OrganizationEntity org = organisations.current();
        List<Raw> alerts = new ArrayList<>();
        unpaid(org, alerts);
        dailyPoints(org, alerts);
        closings(org, alerts);
        instalments(org, alerts);
        return alerts;
    }

    private void instalments(OrganizationEntity org, List<Raw> alerts) {
        Map<Long, LoanEntity> active = new HashMap<>();
        for (LoanEntity l : loans.findByOrganisationIdOrderByIdDesc(org.getId())) {
            if (l.getStatus() == LoanStatus.ACTIVE) {
                active.put(l.getId(), l);
            }
        }
        if (active.isEmpty()) {
            return;
        }
        LocalDate today = organisations.today(org);
        long delay = preferences.current().loanAlertDays();
        for (LoanInstalmentEntity i : instalments.findByOrganisationIdOrderByLoanIdAscSeqAsc(org.getId())) {
            LoanEntity loan = active.get(i.getLoanId());
            if (loan == null || i.getStatus() != InstalmentStatus.DUE) {
                continue;
            }
            AppAlert.Severity severity = instalmentSeverity(i.getDueDate(), today, delay);
            if (severity == null) {
                continue;
            }
            String lender = loan.getReference() == null ? loan.getLender()
                    : loan.getLender() + " · " + loan.getReference();
            boolean late = severity == AppAlert.Severity.CRITICAL;
            alerts.add(new Raw("instalment:" + i.getId(), severity, AppAlert.Kind.PAYMENT, "loans", ModuleArea.TREASURY,
                    late ? "alert.instalment.late" : "alert.instalment.soon", List.of(i.getSeq(), lender),
                    "alert.instalment.detail", List.of(DisplayFormats.money(i.getTotal(), org.currencyUnit()),
                    DisplayFormats.date(i.getDueDate())), null, i.getDueDate()));
        }
    }

    /** Past due: critical; due today or within {@code delay} days: warning; later: none. */
    static AppAlert.Severity instalmentSeverity(LocalDate due, LocalDate today, long delay) {
        if (due.isBefore(today)) {
            return AppAlert.Severity.CRITICAL;
        }
        return due.isAfter(today.plusDays(delay)) ? null : AppAlert.Severity.WARNING;
    }

    private void unpaid(OrganizationEntity org, List<Raw> alerts) {
        Map<Long, Long> paid = new HashMap<>();
        for (Object[] row : transactions.paidBySource(org.getId(), TransactionSource.MAINTENANCE.name())) {
            paid.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        Map<Long, String> registrations = vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId()).stream()
                .collect(Collectors.toMap(VehicleEntity::getId, VehicleEntity::getRegistration));
        Instant now = clock.instant();
        for (MaintenanceEventEntity e : events.findByOrganisationIdOrderByDateDescIdDesc(org.getId())) {
            if (e.getStatus() != MaintenanceEventStatus.RECORDED) {
                continue;
            }
            long due = e.getCost() - paid.getOrDefault(e.getId(), 0L);
            if (due <= 0) {
                continue;
            }
            boolean late = unpaidTooLong(e.getCreatedAt(), now);
            alerts.add(new Raw("unpaid:" + e.getId(), late ? AppAlert.Severity.CRITICAL : AppAlert.Severity.WARNING,
                    AppAlert.Kind.PAYMENT, "maintenance-events", ModuleArea.TREASURY,
                    late ? "alert.unpaid.late" : "alert.unpaid",
                    List.of(registrations.getOrDefault(e.getVehicleId(), ""), DisplayFormats.date(e.getDate())),
                    "alert.unpaid.detail", List.of(DisplayFormats.money(due, org.currencyUnit()),
                    DisplayFormats.money(e.getCost(), org.currencyUnit())), e.getVehicleId(), e.getDate()));
        }
    }

    /** Critical once the intervention has been unpaid for 24 hours. */
    static boolean unpaidTooLong(Instant recordedAt, Instant now) {
        return recordedAt != null && !now.isBefore(recordedAt.plus(PAYMENT_DELAY));
    }

    private void dailyPoints(OrganizationEntity org, List<Raw> alerts) {
        OperationsSettings ops = operations.current();
        if (!ops.started()) {
            return;
        }
        LocalDate today = organisations.today(org);
        LocalDate from = today.minusDays(POINT_LOOKBACK_DAYS);
        if (from.isBefore(ops.startDate())) {
            from = ops.startDate();
        }
        LocalDate to = today.minusDays(1);
        if (to.isBefore(from)) {
            return;
        }
        Map<LocalDate, Integer> pending = points.pendingByDay(org, from, to);
        if (!pending.isEmpty()) {
            int total = pending.values().stream().mapToInt(Integer::intValue).sum();
            LocalDate oldest = pending.keySet().iterator().next();
            alerts.add(new Raw("points", AppAlert.Severity.WARNING, AppAlert.Kind.DAILY_POINT, "cash", ModuleArea.CASH,
                    "alert.points", List.of(total), "alert.points.detail", List.of(DisplayFormats.date(oldest)), null,
                    oldest));
        }
    }

    private void closings(OrganizationEntity org, List<Raw> alerts) {
        closings.delays(org).forEach((accountId, d) -> alerts.add(new Raw("closing:" + accountId,
                AppAlert.Severity.WARNING, AppAlert.Kind.CLOSING, "cash-closings", ModuleArea.CASH, "alert.closing.late",
                List.of(d.accountName(), d.late()), "alert.closing.detail", List.of(DisplayFormats.date(d.since())),
                null, d.since())));
    }
}
