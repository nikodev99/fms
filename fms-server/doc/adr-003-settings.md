# ADR SaaS-003 — Settings (the desktop's Paramètres, per organisation, gated by plan)

Date: 06/12/2026 · Status: accepted (decision 2 to confirm) · Code: `fms-server` 0.3.0-SNAPSHOT (Flyway V5), `apps/web` 0.3.0

## Context
The owner asked for the SaaS settings for every plan, with the advanced-plan settings locked for subscribers without
the right plan. Decided the same day: only the settings the desktop already has are built now (their rules exist in
`fms-domain`); the settings of modules not designed yet (branches, document templates, webhooks, SYSCOHADA chart,
approval workflows, Mobile Money payouts and supplier payments) come with those modules, so no data model is invented
ahead of them. Plan decisions of 06/12/2026: the four roles exist in every plan with fixed rights (adjustable rights =
Standard); repair threshold and vehicle replacement assessment = Standard; payslips = Standard.

## Decisions

| # | Decision | Reason | Consequence |
|---|---|---|---|
| 1 | **Sections built**: start and closings, company (logo), region, vehicle categories, document types, maintenance types, thresholds and alerts, collections and recovery, transaction categories, contributions, ITS (rules + scale), payroll recoveries, provisions. Same keys, defaults, rules and message keys as the desktop | §3: one rule set for the three products | Not here: **Users** (needs the invitation flow: next step), **opening entries** (need accounts and drivers), **backup** (the platform's job; a data export comes with the reports) |
| 2 | **Fixed rights** (`SettingsSection`): owner everything; fleet manager = Fleet sections; accountant = transaction categories, payroll, provisions; cashier none. Start date, company, region and collection policy = owner only. Everyone reads everything | The four roles in every plan with fixed rights (decision 06/12/2026); the other modules need to read these values | **To confirm.** Adjustable rights per module (Standard) come with team management |
| 3 | **Plan gating on the server**: `repair_threshold` (Standard) for the default threshold, the "close to threshold" percentage and the threshold of a vehicle; `advanced_provisions` (Standard) for the bases "% after driver pay", "per vehicle", "per km" (`AllocationPlanRules`). Checked after the domain validation, so input errors come first | Hiding a field is not protection (§12) | Without the feature a stored value stays as it is and only a CHANGE is refused (403 `feature_not_entitled` with `availableIn`). An advanced provision kept after a downgrade can still be switched off (and nothing else) |
| 4 | `GET /api/settings/access`: per section `editable` + `reason` (ROLE / SUBSCRIPTION), per gated feature `entitled` + `availableIn` | The web greys out what the server would refuse, from one source of truth | Locked fields show "🔒 Standard" (link to Settings › Subscription for the owner) |
| 5 | Simple settings in `organisation_setting` (organisation, key → text): the desktop `app_setting` keys and text format. All keys of one form share a version; a PUT carries it (409 `stale_data`); the organisation row is locked during the save; changes traced as `setting` | Several users on one organisation (the desktop has one) | `SettingsFormService` = generic form; adding a setting = keys + domain value + form record |
| 6 | Reference lists: one table per list with `organisation_id`, same constraints as the desktop (case-insensitive unique names, system categories locked by trigger, one open ITS band per date). Generic `ReferenceService` / `ReferenceController` (`DeletableReferenceController` for the lists the desktop lets users delete) | One engine for every list (owner's request: generic, reusable classes) | Deleting a used item is refused by the foreign keys of the modules that use it (`reference.inUse`). Contributions, ITS bands and provisions are never deleted |
| 7 | Delivered values in one SQL function, `fms_seed_organisation_settings(org)`: run by V5 for the existing organisations and by `OrganisationDefaults` at sign-up (second native query of the server, next to the sign-up upsert) | One definition of the defaults instead of SQL + Java copies | Inserts only into empty tables: safe to run twice |
| 8 | Region on the organisation row (country added); applies at once. Currency frozen once an amount exists (vehicle price or threshold, provision amount, default threshold) | Desktop rule; amounts are minor units | The delivered legal amounts (contribution ceilings, ITS scale, minimum tax) are Congo XAF values and do not lock the currency; the modules that record amounts add their check |
| 9 | Company name copied to the organisation name; logo in `stored_file` (bytes in the database, PNG/JPEG recognised by their first bytes, 2 MB, no public URL, previous file deleted) | §6.6 documents carry the logo; sensitive files must not be reachable by URL | The logo does not count yet in `storage_mb` (meter with the documents module) |
| 10 | `ItsBandRules` moved into `fms-domain` (it was in the desktop service); the desktop `ItsBandService` now calls it | The SaaS must not copy business rules | Desktop behaviour unchanged |
| 11 | Catalogue: `repair_threshold` and `advanced_provisions` added to STANDARD; development uses `seed-mode: OVERWRITE` | With `INSERT_MISSING` a feature added to an existing plan never reaches the database | **gu-subscription limitation**, see below |
| 12 | `MeView.organisation.currencyDigits`; web `MoneyInput` exchanges minor units and shows major units | EUR/USD organisations (2 decimals) | The vehicle form still uses minor units directly (XAF only), to align later |
| 13 | A concurrent save detected at commit (`@Version`) answers 409 `stale_data` like the explicit version check | Two saves at the same instant | — |

## gu-subscription: what has to evolve (generic, for every GU product)
`INSERT_MISSING` writes a plan only the first time its code appears; `OVERWRITE` (development only) replaces
administrators' changes and prices. The FMS catalogue will keep gaining features, so before the first production
customer the library needs:
1. a seed mode **`MERGE`**: add the features and limits that are new in the configuration to existing plans, never
   remove or change what an administrator set, never touch prices;
2. a **catalogue version** stored in the database, so each merge is applied once;
3. a **history entry** for every feature or limit added by a merge.
   Not a blocker today: no production customer, development uses `OVERWRITE`.

## Not in this slice
Team members and invitations; opening entries; the checks that need the future modules (category used by a
transaction, start date frozen by closings); storage meter; Row-Level Security (still deferred).

## Verification
- Java: new and changed server classes compiled (JDK 21, `-Xlint:all`, no warning) with the real `fms-domain` and
  `gu-subscription-core` and stand-ins for the Spring / JPA / Hibernate / Security APIs (no Maven Central access).
  **Not compiled against Spring Boot 4.2, not started**: entity mappings (embedded id of `organisation_setting`,
  `bytea`) and derived queries are first checked at startup. Tests: 109 (domain, including the new `ItsBandRulesTest`,
  and the new server tests `AllocationPlanRulesTest`, `SettingsSectionTest`, `CollectionPolicyServiceTest`,
  `ImageKindTest`).
- SQL: V1–V5 applied on PostgreSQL 16; seed function run twice (second run inserts nothing); trigger on system
  categories, single open ITS band, provision value check, unique names, file size check exercised.
- Web: strict type-check, production build, unit tests; settings screens checked in Chrome (1360 px and 390 px)
  against a mock of the API, as owner on Basic (locks shown) and as fleet manager on Standard (read-only sections).

