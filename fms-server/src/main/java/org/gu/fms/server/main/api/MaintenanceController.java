package org.gu.fms.server.main.api;

import org.gu.fms.server.finance.api.TransactionView;
import org.gu.fms.server.main.MaintenanceEventService;
import org.gu.fms.server.main.MaintenancePaymentService;
import org.gu.fms.server.main.MaintenancePlanService;
import org.gu.fms.server.main.RepairService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/**
 * Maintenance: periodic plans with their due dates, interventions (never deleted: cancelled with a reason), and the
 * accumulated repairs per vehicle.
 */
@RestController
@RequestMapping("/api/maintenance")
public class MaintenanceController {

    private final MaintenancePlanService plans;
    private final MaintenanceEventService events;
    private final RepairService repairs;
    private final MaintenancePaymentService payments;

    public MaintenanceController(MaintenancePlanService plans, MaintenanceEventService events, RepairService repairs,
                                 MaintenancePaymentService payments) {
        this.payments = payments;
        this.plans = plans;
        this.events = events;
        this.repairs = repairs;
    }

    @GetMapping("/plans")
    public List<MaintenancePlanView> plans(@RequestParam(required = false) Long vehicleId) {
        return plans.list(vehicleId);
    }

    @PostMapping("/plans")
    public ResponseEntity<MaintenancePlanView> createPlan(@RequestBody MaintenancePlanRequest request) {
        MaintenancePlanView created = plans.create(request);
        return ResponseEntity.created(location(created.id())).body(created);
    }

    @PutMapping("/plans/{id}")
    public MaintenancePlanView updatePlan(@PathVariable long id, @RequestBody MaintenancePlanRequest request) {
        return plans.update(id, request);
    }

    @GetMapping("/events")
    public List<MaintenanceEventView> events(@RequestParam(required = false) Long vehicleId) {
        return events.list(vehicleId);
    }

    @PostMapping("/events")
    public ResponseEntity<MaintenanceEventView> createEvent(@RequestBody MaintenanceEventRequest request) {
        MaintenanceEventView created = events.create(request);
        return ResponseEntity.created(location(created.id())).body(created);
    }

    @PutMapping("/events/{id}")
    public MaintenanceEventView updateEvent(@PathVariable long id, @RequestBody MaintenanceEventRequest request) {
        return events.update(id, request);
    }

    @GetMapping("/events/{id}")
    public MaintenanceEventView event(@PathVariable long id) {
        return events.get(id);
    }

    /** Payments of an intervention and their reversals. */
    @GetMapping("/events/{id}/payments")
    public List<TransactionView> payments(@PathVariable long id) {
        return payments.payments(id);
    }

    /** Pays (part of) an intervention: outflow of the ledger linked to it (cash desk, accountant, owner). */
    @PostMapping("/events/{id}/payments")
    public ResponseEntity<TransactionView> pay(@PathVariable long id, @RequestBody PaymentRequest request) {
        return ResponseEntity.status(201).body(payments.pay(id, request));
    }

    @PostMapping("/events/{id}/cancel")
    public MaintenanceEventView cancelEvent(@PathVariable long id, @RequestBody CancelRequest request) {
        return events.cancel(id, request);
    }

    @GetMapping("/repairs")
    public List<RepairView> repairs() {
        return repairs.list();
    }

    private static java.net.URI location(long id) {
        return ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
    }
}
