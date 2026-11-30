# FMS Server + Web — first slice (shell)

Spring Boot 4.2 · Java 25 · PostgreSQL 17 · React 19 + antd 6 · version 0.1.0-SNAPSHOT

## What this slice contains

| Part | Content |
|---|---|
| `fms-server` | Organisation (tenant), vehicles and vehicle categories API, audit journal, 15-day Standard trial and plan limit via `gu-subscription`, dev tenant stub |
| `apps/web` | Shell: sidebar identical to the desktop (sections, collapse to icons, light/dark/system), vehicles screen (list, search, status filter, create/edit). Other modules show "Module en préparation" |
| Not yet | Login (next slice), category management screen, the other modules |

## Run it locally

Prerequisites: JDK 25, Maven 3.9+, Node 22+, pnpm (`corepack enable pnpm`), Docker.

```bash
# 1. The subscription library, once (and after every change to it).
#    First set <spring-boot.version>4.2.0</spring-boot.version> in its parent pom.
cd gu-subscription && mvn clean install

# 2. Database
cd fms && docker compose up -d

# 3. API (dev profile by default) — builds fms-domain too
mvn -pl fms-server -am spring-boot:run
#    → Flyway creates the schema, the demo organisation gets 6 categories and a 15-day Standard trial

# 4. Web
pnpm install
pnpm web            # http://localhost:5173 (proxies /api to :8080)
```

Environment variables (production): `FMS_DB_URL`, `FMS_DB_USER`, `FMS_DB_PASSWORD`, `SPRING_PROFILES_ACTIVE=prod`.
Without the `dev` profile there is no tenant stub, so every `/api` call answers **401** until login exists.

## API

| Method | Path | Notes |
|---|---|---|
| GET | `/api/vehicles?q=&status=` | Organisation's vehicles, sorted by registration |
| GET | `/api/vehicles/{id}` | 404 if unknown or another organisation's |
| POST | `/api/vehicles` | 201 + `Location`; status defaults to `ACTIVE` |
| PUT | `/api/vehicles/{id}` | Full update; body carries the loaded `version` (409 `stale_data` otherwise) |
| GET | `/api/vehicle-categories?active=` | |
| GET | `/api/subscription/current`, `/usage`, `/plans`, `/invoices`, `/history` | From `gu-subscription` |

No DELETE: a vehicle leaves the fleet as `INACTIVE` or `SOLD`, and the database refuses deletes (trigger).

Amounts are **minor units of the organisation currency** (XAF: francs) as JSON integers. Dates are ISO `yyyy-MM-dd`.

### Errors (RFC 9457, branch on `code`)

| `code` | HTTP | Meaning |
|---|---|---|
| `validation_failed` | 422 | `errors: [{field, messageKey, args}]` — keys from `fms-domain`, translated by each client |
| `stale_data` | 409 | Modified by someone else: reload |
| `not_found` | 404 | |
| `authentication_required` | 401 | No organisation (no login yet outside dev) |
| `malformed_request` | 400 | Unreadable JSON, unknown enum value… |
| `limit_exceeded` | 403 | Plan vehicle limit reached (`max`, `used`) — from gu-subscription |
| `subscription_inactive` | 402 | Trial or subscription over: read-only |

Try it:

```bash
curl -s localhost:8080/api/vehicle-categories
curl -s -X POST localhost:8080/api/vehicles -H 'Content-Type: application/json' \
  -d '{"registration":"bz 1234 a","make":"Toyota","model":"Corolla","categoryId":1,"serviceDate":"2026-11-01","purchasePrice":6500000}'
# registration comes back normalised: "BZ 1234 A"

# Tenant isolation by hand (dev only): another organisation id sees nothing / gets 404
curl -s localhost:8080/api/vehicles -H 'X-Organisation-Id: 999'
```

## How the code is organised

```
fms-server/src/main/java/com/globalunderscore/fms/server
├── platform/tenant     TenantContext (ThreadLocal), DevTenantFilter (dev only), NoTenantException
├── platform/audit      AuditLog → audit_log (jsonb snapshots, immutable)
├── platform/error      ApiProblemHandler, NotFoundException, StaleDataException
├── organisation        OrganisationEntity (currency, time zone), OrganisationService
├── subscription        FmsSubscriberResolver, ActiveVehiclesMeter
├── vehicle             entities, repositories, VehicleService, VehicleCategoryService, VehicleFleetRules
│   └── api             controllers + JSON records
└── dev                 DevDataInitializer, DevOrganisation (dev profile only)
```

Rule for every future module, same as `features/vehicle` on the desktop: the JPA entity only stores; the service
converts to the `fms-domain` record, runs the domain rules (`*Rules.normalize/validate`), adds the database checks,
copies the result back, and writes the audit row in the same transaction.

## Verification status of this slice

| Part | How it was checked |
|---|---|
| `fms-server` Java | Compiled against the real `fms-domain` and `gu-subscription` classes, with stand-ins for the Spring/JPA APIs (no Maven Central access here) under JDK 21. **Not compiled against Spring Boot 4.2, not started.** |
| Flyway migrations | Applied on PostgreSQL 16; cross-tenant category, duplicate plate, case-insensitive category name, delete ban, service-before-acquisition and audit immutability all refused as intended |
| `apps/web` | `tsc` strict, `vite build`, 6 unit tests (Vitest); screens checked in Chrome against a mock API (light, dark, collapsed, narrow, form errors) |

First thing to do: `mvn -pl fms-server -am verify`, then run it and send me any error.

