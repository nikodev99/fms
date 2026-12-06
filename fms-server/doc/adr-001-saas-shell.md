# ADR SaaS-001 — First slice: server shell, vehicles, web shell

Date: 26/11/2026 · Status: accepted (decision 10 to confirm) · Code: `fms-server` 0.1.0-SNAPSHOT, `apps/web` 0.1.0

## Context
First step of the SaaS: a working shell, built step by step. Login comes in the next slice. The business rules
must stay identical to the desktop (instructions §3), so the server reuses `fms-domain` as-is.

## Decisions

| # | Decision | Reason | Consequence |
|---|---|---|---|
| 1 | `fms-server` is a module of the monorepo with **`spring-boot-starter-parent` 4.2.0** as parent, Java 25 | `fms-parent` carries desktop settings (release 17, JavaFX, JUnit 5 BOM) that must not leak into the server | `mvn -pl fms-server -am` builds the domain then the server. `fms-domain` stays release 17 and runs on Java 25 |
| 2 | JPA entities only store; rules stay in `fms-domain` | One rule set for desktop and SaaS | Service flow: entity → domain record → `*Rules.normalize/validate` → database checks → `entity.apply(...)` → audit |
| 3 | Ids: `bigint generated always as identity` | The domain records use `Long` ids | Offline mobile creations (later) will carry a client UUID as idempotency key, not as primary key |
| 4 | Multi-tenancy: one schema, `organisation_id` on every table, every repository method scoped by organisation; composite FK `(organisation_id, category_id)` | Isolation must not depend on remembering a filter | PostgreSQL Row-Level Security is added with the login slice, as a second barrier (**not done in SaaS-002: still to do**) |
| 5 | Tenant from `TenantContext` (ThreadLocal, set by a filter). Dev profile: stub attaching every request to the demo organisation (or `X-Organisation-Id`) | Shell without login | Without the dev profile there is no filter: every `/api` call answers 401. The login filter will fill the same context (**stub removed by ADR SaaS-002: `TenantContextFilter` reads the access token**) |
| 6 | Money: `bigint` minor units of the organisation currency; the organisation holds currency, decimals and time zone; "today" is computed in the organisation zone | Instructions §17 and §19 | JSON amounts are integers; the browser only formats them |
| 7 | No Bean Validation on requests: validation errors are the domain's `FieldError` (field, message key, args), sent as 422 | Same refusals as the desktop, same message keys | The web translates the keys with the desktop texts (`messages.properties` copied in `fr.ts`) |
| 8 | Optimistic lock: PUT carries the `version` the client loaded; mismatch → 409 `stale_data` | Two users editing the same vehicle must not overwrite each other | Same behaviour as the desktop `StaleDataException` |
| 9 | `audit_log` with jsonb before/after snapshots, written in the same transaction; UPDATE/DELETE refused by trigger. DELETE on `vehicle` refused by trigger | Instructions §15 | Vehicles leave the fleet as `INACTIVE`/`SOLD` |
| 10 | Plan limit `active_vehicles` counts every vehicle **except `SOLD` and `INACTIVE`**; checked on creation and when a vehicle returns to the fleet | Counting only `ACTIVE` would let an owner park vehicles "under maintenance" to exceed the plan | **To confirm.** Existing vehicles are never blocked or deleted when over the limit (§12) |
| 11 | Vehicle categories per organisation; the desktop's 6 defaults seeded at organisation creation; none is "system" (desktop ADR-004) | Same as desktop | Category management screen comes with the settings slice |
| 12 | Web: Vite + React 19 + TypeScript strict + antd 6 + TanStack Router (filters in the URL) + TanStack Query + React Hook Form + Zod; desktop palette; sidebar generated from a mirror of `AppRoutes` | Choices of 23/11/2026; one design across products | Locked modules show "Module en préparation" |
| 13 | Subscription: `gu-subscription` wired now (15-day Standard trial at organisation creation, vehicle limit). No prices configured. **Trial at creation superseded by ADR SaaS-002 #11: the owner chooses** | Plan limits from day one; prices not decided | Issuing an invoice fails with `price_not_found` until prices are set |

## Not in this slice
Login (JWT + refresh token) with RLS; category settings; OpenAPI + generated `apps/api-client`; paging; the other modules.

## Verification
Server Java compiled against the real `fms-domain` and `gu-subscription` classes with Spring/JPA stand-ins (no
Maven Central access) — not yet compiled against Spring Boot 4.2 nor started. Migrations applied and their
constraints exercised on PostgreSQL 16. Web: strict type-check, production build, 6 unit tests, screens checked in
Chrome against a mock API.
