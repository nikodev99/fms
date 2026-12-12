package org.gu.fms.server.alert;

import org.gu.fms.domain.document.DocumentStatus;
import org.gu.fms.domain.document.DocumentType.DocumentSubject;
import org.gu.fms.domain.finance.ClosingFrequency;
import org.gu.fms.domain.finance.OperationsSettings;
import org.gu.fms.domain.maintenance.DueStatus;
import org.gu.fms.domain.maintenance.MaintenanceEvent;
import org.gu.fms.domain.maintenance.MaintenancePlan;
import org.gu.fms.domain.maintenance.MaintenanceType;
import org.gu.fms.domain.vehicle.Vehicle;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.doc.ComplianceService;
import org.gu.fms.server.doc.api.ComplianceRowView;
import org.gu.fms.server.doc.api.DocumentView;
import org.gu.fms.server.fund.FundService;
import org.gu.fms.server.main.MaintenancePlanService;
import org.gu.fms.server.main.MaintenanceTypeEntity;
import org.gu.fms.server.settings.*;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Severity rules of the desktop AlertService, on the SaaS modules: what is critical, what only warns, who is blocked.
 * The collaborators are replaced by fixed answers (no database).
 */
class AlertServiceTest {

    /** Funds below zero returned by the stand-in fund service. */
    private static List<FundService.Shortfall> shortfalls = List.of();
    /** Owed to the envelopes and not received, returned by the stand-in. */
    private static FundService.Shortfall carried;

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);
    private static final Instant NOW = Instant.parse("2026-12-07T08:00:00Z");

    @Test
    void collectionsThatDoNotCoverTheEnvelopesAskToReviewTheProvisions() {
        carried = new FundService.Shortfall(0, "Salaires, Taxes", "12 500 FCFA");
        try {
            AppAlert alert = only(service(true, List.of(), List.of(), true, true).collect());
            assertEquals("fund:carried", alert.key());
            assertEquals(AppAlert.Severity.WARNING, alert.severity());
            assertFalse(alert.blocking());
            assertEquals("alert.fund.carried.title", alert.titleKey());
            assertEquals(List.of("12 500 FCFA"), alert.titleArgs());
            assertEquals(List.of("Salaires, Taxes"), alert.detailArgs());
        } finally {
            carried = null;
        }
    }

    @Test
    void aNegativeFundWarnsWithoutBlocking() {
        shortfalls = List.of(new FundService.Shortfall(5, "Entretien", "35 000 FCFA"));
        try {
            AppAlert alert = only(service(true, List.of(), List.of(), true, true).collect());
            assertEquals("fund:5", alert.key());
            assertEquals(AppAlert.Kind.FUND, alert.kind());
            assertEquals(AppAlert.Severity.WARNING, alert.severity());
            assertFalse(alert.blocking());
            assertEquals(List.of("Entretien"), alert.titleArgs());
            assertEquals(List.of("35 000 FCFA"), alert.detailArgs());
        } finally {
            shortfalls = List.of();
        }
    }

    // ------------------------------------------------------------------ start date

    @Test
    void missingStartDateIsCriticalAndBlocksOnlyTheOwner() {
        AppAlert forOwner = only(service(false, List.of(), List.of(), true, true).collect());
        assertEquals("start", forOwner.key());
        assertTrue(forOwner.critical());
        assertTrue(forOwner.blocking());

        AppAlert forManager = only(service(false, List.of(), List.of(), false, true).collect());
        assertTrue(forManager.critical());
        assertFalse(forManager.canFix());
        assertFalse(forManager.blocking());
    }

    // ------------------------------------------------------------------ documents

    @Test
    void expiredDocumentOfAVehicleInServiceIsCritical() {
        AppAlert a = only(service(true, List.of(row(DocumentSubject.VEHICLE, true, DocumentStatus.EXPIRED, -3)),
                List.of(), true, true).collect());
        assertTrue(a.critical());
        assertTrue(a.blocking());
        assertEquals("alert.document.expired", a.titleKey());
        assertEquals("alert.document.expiredDetail", a.detailKey());
        assertEquals(7L, a.vehicleId());
        assertEquals(AppAlert.OutOfService.VEHICLE, a.outOfService());
    }

    @Test
    void expiredDocumentOfAnImmobilisedVehicleOnlyWarns() {
        AppAlert a = only(service(true, List.of(row(DocumentSubject.VEHICLE, false, DocumentStatus.EXPIRED, -3)),
                List.of(), true, true).collect());
        assertEquals(AppAlert.Severity.WARNING, a.severity());
        assertFalse(a.blocking());
    }

    @Test
    void expiringOrMissingDocumentsWarn() {
        List<AppAlert> alerts = service(true, List.of(
                row(DocumentSubject.DRIVER, true, DocumentStatus.EXPIRING, 10),
                row(DocumentSubject.DRIVER, true, DocumentStatus.MISSING, null)), List.of(), true, true).collect();
        assertEquals(2, alerts.size());
        for (AppAlert a : alerts) {
            assertEquals(AppAlert.Severity.WARNING, a.severity());
            assertEquals(7L, a.driverId());
            assertNull(a.vehicleId());
            assertEquals(AppAlert.OutOfService.DRIVER, a.outOfService());
        }
    }

    @Test
    void cashierSeesTheCriticalDocumentWithoutBeingBlockedNorOfferedOutOfService() {
        AppAlert a = only(service(true, List.of(row(DocumentSubject.VEHICLE, true, DocumentStatus.EXPIRED, -1)),
                List.of(), false, false).collect());
        assertTrue(a.critical());
        assertFalse(a.canFix());
        assertFalse(a.blocking());
        assertNull(a.outOfService());
    }

    // ------------------------------------------------------------------ maintenance

    @Test
    void overdueServiceOfAnActiveVehicleIsCritical() {
        AppAlert a = only(service(true, List.of(), List.of(plan(VehicleStatus.ACTIVE, DueStatus.OVERDUE)), true, true)
                .collect());
        assertTrue(a.critical());
        assertEquals("alert.maintenance.overdue", a.titleKey());
        assertEquals(List.of("Vidange", "BZ 300 A"), a.titleArgs());
        assertEquals("alert.maintenance.detail.date", a.detailKey());
    }

    @Test
    void overdueServiceOfAVehicleAlreadyUnderMaintenanceOnlyWarns() {
        AppAlert a = only(service(true, List.of(), List.of(plan(VehicleStatus.UNDER_MAINTENANCE, DueStatus.OVERDUE)),
                true, true).collect());
        assertEquals(AppAlert.Severity.WARNING, a.severity());
    }

    @Test
    void soonDueWarnsAndUpToDateOrRetiredVehiclesSayNothing() {
        assertEquals(AppAlert.Severity.WARNING, only(service(true, List.of(),
                List.of(plan(VehicleStatus.ACTIVE, DueStatus.DUE_SOON)), true, true).collect()).severity());
        assertTrue(service(true, List.of(), List.of(plan(VehicleStatus.ACTIVE, DueStatus.OK),
                plan(VehicleStatus.SOLD, DueStatus.OVERDUE)), true, true).collect().isEmpty());
    }

    @Test
    void criticalComeFirst() {
        List<AppAlert> alerts = service(true,
                List.of(row(DocumentSubject.DRIVER, true, DocumentStatus.EXPIRING, 5)),
                List.of(plan(VehicleStatus.ACTIVE, DueStatus.OVERDUE)), true, true).collect();
        assertEquals(AppAlert.Severity.CRITICAL, alerts.get(0).severity());
        assertEquals(AppAlert.Severity.WARNING, alerts.get(1).severity());
    }

    @Test
    void unpaidInterventionBlocksTheCashDeskButOffersNoOutOfService() {
        TreasuryAlerts.Raw unpaid = new TreasuryAlerts.Raw("unpaid:4", AppAlert.Severity.CRITICAL,
                AppAlert.Kind.PAYMENT, "maintenance-events", ModuleArea.TREASURY, "alert.unpaid.late",
                List.of("BZ 300 A", "01/12/2026"), "alert.unpaid.detail", List.of("5 000 FCFA", "5 000 FCFA"), 7L,
                TODAY.minusDays(7));
        AppAlert cashier = only(service(true, List.of(), List.of(), false, false, true, List.of(unpaid)).collect());
        assertTrue(cashier.canFix());
        assertTrue(cashier.blocking());
        assertNull(cashier.outOfService());
        AppAlert fleetManager = only(service(true, List.of(), List.of(), false, true, false, List.of(unpaid)).collect());
        assertFalse(fleetManager.blocking());
        assertNull(fleetManager.outOfService());
    }

    @Test
    void unpaidBecomesCriticalAfter24Hours() {
        Instant recorded = Instant.parse("2026-12-07T08:00:00Z");
        assertFalse(TreasuryAlerts.unpaidTooLong(recorded, Instant.parse("2026-12-08T07:59:59Z")));
        assertTrue(TreasuryAlerts.unpaidTooLong(recorded, Instant.parse("2026-12-08T08:00:00Z")));
        assertFalse(TreasuryAlerts.unpaidTooLong(null, Instant.parse("2026-12-08T08:00:00Z")));
    }

    // ------------------------------------------------------------------ fixtures

    private static AppAlert only(List<AppAlert> alerts) {
        assertEquals(1, alerts.size());
        return alerts.getFirst();
    }

    /**
     * @param ownerRole    the member can change Settings › Start (owner)
     * @param fleetRole    the member can change the fleet (owner, fleet manager)
     */
    private static AlertService service(boolean started, List<ComplianceRowView> rows,
                                        List<MaintenancePlanService.ScheduledPlan> plans, boolean ownerRole,
                                        boolean fleetRole) {
        return service(started, rows, plans, ownerRole, fleetRole, false, List.of());
    }

    private static AlertService service(boolean started, List<ComplianceRowView> rows,
                                        List<MaintenancePlanService.ScheduledPlan> plans, boolean ownerRole,
                                        boolean fleetRole, boolean treasuryRole, List<TreasuryAlerts.Raw> treasuryAlerts) {
        ComplianceService compliance = new ComplianceService(null, null, null, null, null, null, null) {
            @Override
            public List<ComplianceRowView> rows() {
                return rows;
            }
        };
        MaintenancePlanService maintenance = new MaintenancePlanService(null, null, null, null, null, null, null, null,
                null) {
            @Override
            public List<ScheduledPlan> schedule() {
                return plans;
            }
        };
        OperationsSettingsService operations = new OperationsSettingsService(null, null, null, null) {
            @Override
            public OperationsSettings current() {
                return new OperationsSettings(started ? TODAY.minusMonths(1) : null, ClosingFrequency.DAY);
            }
        };
        SettingsAccess access = new SettingsAccess(null, null) {
            @Override
            public boolean roleCanEdit(EditArea area) {
                return area == SettingsSection.OPERATIONS ? ownerRole
                        : area == ModuleArea.TREASURY ? treasuryRole : area == ModuleArea.FLEET && fleetRole;
            }
        };
        TreasuryAlerts treasury = new TreasuryAlerts(null, null, null, null, null, null, null, null, null, null, null) {
            @Override
            public List<Raw> collect() {
                return treasuryAlerts;
            }
        };
        FundService funds = new FundService(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null) {
            @Override
            public List<Shortfall> negative() {
                return shortfalls;
            }

            @Override
            public Shortfall carriedOver() {
                return carried;
            }
        };
        return new AlertService(compliance, maintenance, operations, access, treasury, funds);
    }

    private static ComplianceRowView row(DocumentSubject subject, boolean inService, DocumentStatus status,
                                         Integer daysLeft) {
        DocumentView doc = daysLeft == null ? null : new DocumentView(1, 0, 3, "Assurance", subject, 7, "BZ 300 A",
                "N1", null, null, TODAY.plusDays(daysLeft), null, true, null, List.of(), NOW);
        return new ComplianceRowView(subject + ":7:3", subject, 7, "BZ 300 A", inService, List.of(7L), "BZ 300 A", 3,
                "Assurance", true, doc, status, daysLeft == null ? null : (long) daysLeft);
    }

    private static MaintenancePlanService.ScheduledPlan plan(VehicleStatus status, DueStatus due) {
        VehicleEntity vehicle = new VehicleEntity(1L, NOW);
        vehicle.apply(new Vehicle(null, 0, "BZ 300 A", "Toyota", "Corolla", 1L, status, null, TODAY.minusYears(1),
                null, null, 50_000L, null, null), NOW);
        setId(vehicle, 7L);
        MaintenanceTypeEntity type = new MaintenanceTypeEntity(1L, NOW);
        type.apply(new MaintenanceType(null, 0, "Vidange", MaintenanceEvent.MaintenanceKind.SERVICE, null, null, true), NOW);
        MaintenancePlan p = new MaintenancePlan(11L, 0, 7L, 2L, 90L, null, TODAY.minusDays(100), null, true, null);
        return new MaintenancePlanService.ScheduledPlan(p, p, due, vehicle, type);
    }

    private static void setId(Object entity, long id) {
        try {
            Field f = entity.getClass().getDeclaredField("id");
            f.setAccessible(true);
            f.set(entity, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
