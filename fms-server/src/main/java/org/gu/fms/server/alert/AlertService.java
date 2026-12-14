package org.gu.fms.server.alert;

import org.gu.fms.domain.document.DocumentStatus;
import org.gu.fms.domain.document.DocumentType.DocumentSubject;
import org.gu.fms.domain.maintenance.DueStatus;
import org.gu.fms.domain.maintenance.MaintenancePlan;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.doc.ComplianceService;
import org.gu.fms.server.doc.api.ComplianceRowView;
import org.gu.fms.server.fund.FundService;
import org.gu.fms.server.main.MaintenancePlanService;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.settings.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * What needs an update, the SaaS twin of the desktop AlertService for the modules the SaaS has: start date, documents,
 * maintenance plans, and the treasury ({@link TreasuryAlerts}: unpaid interventions, daily points, closings). Loans
 * come with their module.
 * <p>
 * Critical (blocking), as on the desktop: start date not chosen; expired document of a vehicle in service (ACTIVE) or
 * of an active driver; overdue maintenance on an ACTIVE vehicle; intervention unpaid for 24 hours. The rest is a
 * warning. A critical alert blocks only a
 * member whose role can fix it ({@link AppAlert#blocking()}).
 */
@Service
@Transactional(readOnly = true)
public class AlertService {

    private final ComplianceService compliance;
    private final MaintenancePlanService maintenance;
    private final OperationsSettingsService operations;
    private final SettingsAccess access;
    private final TreasuryAlerts treasury;
    private final FundService funds;

    public AlertService(ComplianceService compliance, MaintenancePlanService maintenance,
                        OperationsSettingsService operations, SettingsAccess access, TreasuryAlerts treasury,
                        FundService funds) {
        this.funds = funds;
        this.treasury = treasury;
        this.compliance = compliance;
        this.maintenance = maintenance;
        this.operations = operations;
        this.access = access;
    }

    /** Current alerts, critical first, then by date. */
    public List<AppAlert> collect() {
        List<AppAlert> alerts = new ArrayList<>();
        startDate(alerts);
        documents(alerts);
        maintenance(alerts);
        for (TreasuryAlerts.Raw r : treasury.collect()) {
            alerts.add(alert(r.key(), r.severity(), r.kind(), r.route(), r.area(), r.titleKey(), r.titleArgs(),
                    r.detailKey(), r.detailArgs(), r.vehicleId(), null, r.date()));
        }
        for (FundService.Shortfall f : funds.negative()) {
            alerts.add(alert("fund:" + f.fundId(), AppAlert.Severity.WARNING, AppAlert.Kind.FUND, "funds",
                    ModuleArea.TREASURY_CONTROL, "alert.fund.negative.title", List.of(f.name()),
                    "alert.fund.negative.detail", List.of(f.shortfall()), null, null, null));
        }
        // the collections do not cover what the envelopes are owed: review the provisions (decision of 12/12/2026)
        FundService.Shortfall late = funds.carriedOver();
        if (late != null) {
            alerts.add(alert("fund:carried", AppAlert.Severity.WARNING, AppAlert.Kind.FUND, "funds",
                    ModuleArea.FUNDS, "alert.fund.carried.title", List.of(late.shortfall()),
                    "alert.fund.carried.detail", List.of(late.name()), null, null, null));
        }
        alerts.sort(Comparator.comparing(AppAlert::severity)
                .thenComparing(a -> a.date() == null ? LocalDate.MAX : a.date()));
        return List.copyOf(alerts);
    }

    /** Nothing is inferred: the start date must be chosen (Settings › Start and closings, owner). */
    private void startDate(List<AppAlert> alerts) {
        if (!operations.current().started()) {
            alerts.add(alert("start", AppAlert.Severity.CRITICAL, AppAlert.Kind.SETUP, "settings",
                    SettingsSection.OPERATIONS, "alert.start.missing", List.of(), "alert.start.missingDetail",
                    List.of(), null, null, null));
        }
    }

    private void documents(List<AppAlert> alerts) {
        for (ComplianceRowView r : compliance.rows()) {
            if (r.status() == DocumentStatus.VALID) {
                // up to date but no scan or photo: a reminder to add the file (a document renewed by a payment starts
                // without one, ADR SaaS-014); an expired or expiring document already has its own alert
                if (r.document() != null && r.document().files().isEmpty()) {
                    boolean vehicle = r.subject() == DocumentSubject.VEHICLE;
                    String owner = r.subject() == DocumentSubject.DRIVER && !r.vehicleLabel().isEmpty()
                            ? r.ownerLabel() + " · " + r.vehicleLabel() : r.ownerLabel();
                    alerts.add(alert("docfile:" + r.key(), AppAlert.Severity.INFO, AppAlert.Kind.DOCUMENT, "documents",
                            ModuleArea.FLEET, "alert.document.noFile", List.of(r.typeName(), owner),
                            "alert.document.noFileDetail", List.of(), vehicle ? r.ownerId() : null,
                            vehicle ? null : r.ownerId(), r.document().expiresOn()));
                }
                continue;
            }
            boolean critical = r.status() == DocumentStatus.EXPIRED && r.ownerInService();
            String owner = r.subject() == DocumentSubject.DRIVER && !r.vehicleLabel().isEmpty()
                    ? r.ownerLabel() + " · " + r.vehicleLabel() : r.ownerLabel();
            LocalDate expiry = r.document() == null ? null : r.document().expiresOn();
            String detailKey;
            List<Object> detailArgs;
            if (expiry == null) {
                detailKey = "alert.document.missingDetail";
                detailArgs = List.of();
            } else if (r.status() == DocumentStatus.EXPIRED) {
                detailKey = "alert.document.expiredDetail";
                detailArgs = List.of(DisplayFormats.date(expiry));
            } else {
                detailKey = "alert.document.expiringDetail";
                detailArgs = List.of(DisplayFormats.date(expiry), r.daysLeft());
            }
            boolean vehicle = r.subject() == DocumentSubject.VEHICLE;
            alerts.add(alert("doc:" + r.key(), critical ? AppAlert.Severity.CRITICAL : AppAlert.Severity.WARNING,
                    AppAlert.Kind.DOCUMENT, "documents", ModuleArea.FLEET,
                    "alert.document." + r.status().name().toLowerCase(Locale.ROOT), List.of(r.typeName(), owner),
                    detailKey, detailArgs, vehicle ? r.ownerId() : null, vehicle ? null : r.ownerId(), expiry));
        }
    }

    private void maintenance(List<AppAlert> alerts) {
        for (MaintenancePlanService.ScheduledPlan s : maintenance.schedule()) {
            VehicleStatus vs = s.vehicle().getStatus();
            if (!s.plan().active() || vs == VehicleStatus.SOLD || vs == VehicleStatus.INACTIVE) {
                continue;
            }
            if (s.status() != DueStatus.OVERDUE && s.status() != DueStatus.DUE_SOON) {
                continue;
            }
            boolean critical = s.status() == DueStatus.OVERDUE && vs == VehicleStatus.ACTIVE;
            MaintenancePlan e = s.effective();
            String detailKey;
            List<Object> detailArgs;
            if (e.nextDueDate() != null && e.nextDueKm() != null) {
                detailKey = "alert.maintenance.detail.both";
                detailArgs = List.of(DisplayFormats.date(e.nextDueDate()), e.nextDueKm());
            } else if (e.nextDueDate() != null) {
                detailKey = "alert.maintenance.detail.date";
                detailArgs = List.of(DisplayFormats.date(e.nextDueDate()));
            } else {
                detailKey = "alert.maintenance.detail.km";
                detailArgs = List.of(e.nextDueKm());
            }
            alerts.add(alert("plan:" + s.plan().id(), critical ? AppAlert.Severity.CRITICAL : AppAlert.Severity.WARNING,
                    AppAlert.Kind.MAINTENANCE, "maintenance", ModuleArea.FLEET,
                    s.status() == DueStatus.OVERDUE ? "alert.maintenance.overdue" : "alert.maintenance.soon",
                    List.of(s.type() == null ? "" : s.type().getName(), s.vehicle().getRegistration()), detailKey,
                    detailArgs, s.vehicle().getId(), null, e.nextDueDate()));
        }
    }

    private AppAlert alert(String key, AppAlert.Severity severity, AppAlert.Kind kind, String route, EditArea area,
                           String titleKey, List<Object> titleArgs, String detailKey, List<Object> detailArgs,
                           Long vehicleId, Long driverId, LocalDate date) {
        boolean canFix = access.roleCanEdit(area);
        boolean fleet = access.roleCanEdit(ModuleArea.FLEET);
        // putting out of service is offered for a real problem, not for a reminder (a file to add)
        boolean offered = (kind == AppAlert.Kind.DOCUMENT || kind == AppAlert.Kind.MAINTENANCE)
                && severity != AppAlert.Severity.INFO;
        AppAlert.OutOfService action = !fleet || !offered ? null
                : vehicleId != null ? AppAlert.OutOfService.VEHICLE
                : driverId != null ? AppAlert.OutOfService.DRIVER : null;
        return new AppAlert(key, severity, kind, route, titleKey, titleArgs, detailKey, detailArgs, vehicleId, driverId,
                date, canFix, severity == AppAlert.Severity.CRITICAL && canFix, action);
    }
}
