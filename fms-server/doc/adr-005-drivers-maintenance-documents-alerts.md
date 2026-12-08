# ADR SaaS-005 — Drivers, maintenance, documents, alerts and browser notifications

Date: 07/12/2026 · Status: accepted · Code: `fms-server` 0.3.0-SNAPSHOT (Flyway V7), `apps/web` 0.3.0

## Context
The owner asked for drivers, maintenance and documents management with alerts, browser notifications if possible,
and critical alerts handled "like the desktop" (blocking dialog with "Update" / "Put out of service"). The desktop
(ADR desktop-002, -004) and the shared domain (`DriverRules`, `AssignmentRules`, `MaintenancePlanRules`,
`MaintenanceEventRules`, `RepairAssessment`, `DocumentRules`) already define every rule: the SaaS ports them, it does
not invent new ones (§3).

Decided with the owner the same day: (1) intervention payments wait for the Treasury module; (2) browser
notifications while a FMS tab is open, no Web Push yet; (3) owner and fleet manager change these modules and are the
only ones blocked; (4) document attachments now.

## Decisions

| # | Decision | Reason | Consequence |
|---|---|---|---|
| 1 | Same tables and safety nets as desktop V005, V006, V008, with `organisation_id` and composite foreign keys `(organisation_id, id)` (Flyway V7). Never deleted: drivers (status LEFT), assignments (end date), interventions (cancelled with a reason, then frozen by a trigger). Partial unique indexes: one open PRIMARY per vehicle and per driver, one active plan per vehicle/type, one current document per owner/type | Financial history and attribution of collections (§4.2, §15); a row can never point at another tenant's row | `vehicle` and `stored_file` get a `(organisation_id, id)` unique constraint |
| 2 | `ModuleArea.FLEET` (owner, fleet manager) next to `SettingsSection`, both `EditArea`; `SettingsAccess.requireEdit(EditArea)`; `/api/settings/access` returns `modules`. Applied to vehicles too | One place decides who changes what; the "out of service" action changes vehicles and drivers, so vehicles follow the same rule | Before this ADR any member could change a vehicle |
| 3 | Maintenance: plans keep only the reference typed by the user; due date and status computed on each read from the interventions and the vehicle's service date (`MaintenancePlanRules.withHistory`). An intervention raises the vehicle's mileage when higher, never lowers it (own audit trace) | Desktop behaviour; cancelling a wrong intervention fixes the due date by itself | `MaintenancePlanService.schedule()` is also what the alerts read |
| 4 | Intervention payment and the critical "unpaid after 24 h" alert: **not in this step** (owner, 07/12/2026). `maintenance_event.created_at` is kept as the recording time the rule will use | The SaaS has no accounts or transactions yet; building them here would pre-empt the Treasury module | The cost already feeds the accumulated repairs |
| 5 | Accumulated repairs on every plan; threshold, used share and level only with `repair_threshold` (Standard), as decided on 06/12/2026 | Plan catalogue | Basic sees the total and a lock on the threshold column |
| 6 | Documents: renewal keeps the old one in the history; only the current one can be deleted (its predecessor becomes current again); an expired document can be recorded (reported, not refused). Compliance = every vehicle in the fleet and every driver not gone × every active mandatory type, plus current documents of optional types; a driver's document counts for the vehicles he drives today | Desktop ComplianceService | |
| 7 | Attachments: PDF, PNG, JPEG recognised on the bytes, 10 MB max, stored in `stored_file` (SHA-256 checked when read), sent as the raw body, read only through `/api/documents/files/{id}` with the access token (`Cache-Control: private, no-store`). Counted against `storage_mb` by a new `StorageMeter` (megabytes rounded up, logo included) | §6.6: no predictable public URL; plan limits 1 / 10 / 50 GB | The desktop's photo straightening and compression is not ported: a photo above 10 MB is refused |
| 8 | Alerts: `GET /api/alerts`, same severities as the desktop for the SaaS modules — critical: start date not chosen, expired document of an ACTIVE vehicle or an ACTIVE driver, overdue maintenance on an ACTIVE vehicle; the rest warns. Texts are message keys + arguments (translated by the web). Each alert says whether the member `canFix` it and whether it is `blocking` (critical and can fix) | Desktop AlertService; a member without the right is not blocked (desktop AlertGate) | Loans, daily points, closings and unpaid interventions come with their modules |
| 9 | Blocking: a dialog that cannot be closed on every page except those that fix the blocking alerts, plus vehicles and drivers. Two ways out per alert: "Update" (opens the module) or "Put out of service" (`POST /api/alerts/out-of-service`: vehicle IMMOBILISED for a document, UNDER_MAINTENANCE for a service; driver SUSPENDED). The server looks the alert up again before acting | Desktop AlertGate; the client cannot ask to immobilise an arbitrary vehicle | Members who cannot fix see a banner instead |
| 10 | Browser notifications: Notification API while a FMS tab is open, opt-in per browser (permission asked on the click). Alerts refetched every 5 min, also in a background tab; a notification for each alert this browser has not shown yet (one summary above 3); shown keys shared between tabs (localStorage) | Owner's choice; nothing to run on the server | No notification when every FMS tab is closed: Web Push (service worker, VAPID keys, subscriptions, JobRunr sender) to decide with the mobile app |
| 11 | Jackson 3: request records use boxed types only (`RequestBodiesTest` covers the new ones) | See the 400 fix of 07/12/2026 | |

## Not ported yet
Opening repairs (before the start date), driver deposits and their movements, the vehicle's own list of drivers and
documents inside its form, photo optimisation of attachments.

## Tests
Server: `AlertServiceTest` (severities, who is blocked, out-of-service offer, order), `ModuleAreaTest`,
`StoredFilesTest` (formats, names, fingerprint), `StorageMeterTest`, `RequestBodiesTest`; database safety nets checked
on PostgreSQL 16 (pay agreement, open primary, fixed parties, no delete, type/owner match, one current document,
cancelled intervention frozen). Web: `notifications.test.ts` (what is notified, summary, gate pages), `t.test.ts`
(choice messages of the desktop).

