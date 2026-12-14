# FMS Server + Web — treasury, payroll, loans, dashboard, team, profile, funds, Standard reports and Premium planning

Spring Boot 4.2 · Java 25 · PostgreSQL 17 · Spring Data JPA · JobRunr 9.1 · React 19 + antd 6 · version 0.3.0-SNAPSHOT

## What this slice contains

| Part | Content |
|---|---|
| Accounts | Sign-up with e-mail verification, sign-in, optional 2-step verification by e-mail code, forgotten password, refresh-token rotation, security trail. See `docs/saas/adr-002-accounts-jobs-onboarding.md` |
| Subscription choice (owner) | Free trial with optional consent to automatic payment, or a paid plan now (dev: simulated payment → celebration → dashboard) |
| Background jobs | JobRunr, shared by all instances through PostgreSQL: one job per outbox e-mail (with retries), outbox catch-up, security cleanup, subscription maintenance |
| Settings (slice 3) | The desktop's settings, per organisation, with the same domain rules: start and closings, company (logo), region, vehicle categories, document and maintenance types, thresholds and alerts, collections and recovery, transaction categories, contributions, ITS, payroll recoveries, provisions. Fixed rights of the four roles; Standard-only fields locked (`repair_threshold`, `advanced_provisions`). See `docs/saas/adr-003-settings.md` |
| Slice 1 | Vehicles, categories, audit journal, plan limit — now behind real authentication |
| Fleet modules | Drivers and assignments, maintenance plans and interventions, documents with files, alerts with the blocking gate. See `docs/saas/adr-005-drivers-maintenance-documents-alerts.md` |
| Treasury (V8) | Accounts and internal transfers, the single cash ledger, direct transactions and reversals, driver collections and credit notes, daily point, closings by period, driver accounts, collection calendar, payment of interventions, cash alerts. See `docs/saas/adr-006-treasury-collections-cash.md` |
| Payroll, loans, dashboard (V9) | Monthly payslips (draft → validated → paid outside the application), salary advances, loans with their schedule, disbursement, instalments and loans already running at the start date, instalment alerts, the dashboard. See `docs/saas/adr-007-payroll-loans-dashboard.md` |
| Team, profile, cash count (V10) | Invitations by e-mail (owner, plan's "users" limit), roles and deactivation, everyone's security trail; profile (name, phone, password, e-mail address confirmed by link, signed-in devices with remote sign-out, own activity); notes and coins counted at a cash closing; payroll drafts always live with a confirmed validation; first payroll month prorated; dashboard by month, by role, read in aggregates. See `docs/saas/adr-008-team-profile-cash-count-dashboard.md` |
| Employees, funds, Standard reports (V11) | Basic: employees other than drivers (owner included) paid a monthly salary, payslips prepared with the drivers'. Standard: funds (GL) — envelopes on the real cash for each provision, the salaries and each loan, filled at the validation of the daily point, used by the outflows, the rest being the owner's; complete follow-up of the loans; true profit per vehicle; drivers compared with regularity and projection; this month against last year; simple cash forecast. See `docs/saas/adr-009-employees-funds-standard-reports.md` |
| Envelopes to the point (V12) | Salaries, Taxes and owner by default; what an envelope is owed apart from what it received (never more than received, the rest carried and alerted); commissions and their charges from each driver's own collection, a vehicle's loan from that vehicle's; payslip regularisation (withholdings to Taxes, gaps register); company taxes; daily cash split; month's plan in Basic. See `docs/saas/adr-010-envelopes-to-the-point.md` |
| GL numbers, loan fees (V13) | 5-digit GL numbers inspired by SYSCOHADA (owner 10400, Salaries 42200, Taxes 44000, loans 162xx, provisions 198xx); the GL of a category set from its row or its drawer, system categories included (V5's lock let nothing through); fees and insurance withheld at a loan's disbursement, posted once, never added to the instalments; envelopes in Basic locked, or frozen (read only) after Standard. See `docs/saas/adr-011-gl-numbers-upfront-fees.md` |
| One Emprunts GL (V14) | Every loan in one GL (16200), each due and movement keeping its loan; a loan owed only in the month of its instalments (daily share); default GL of the categories (salaries and advances → Salaires, charges and taxes → Taxes, instalments → Emprunts, the rest the owner's); the daily split shows what each GL is owed and what stays owed. See `docs/saas/adr-012-single-loans-gl-default-categories.md` |
| Loans switch, vehicle provisions, Premium planning (V15) | Owner setting: the collections fund the loans (on by default; off switches the Emprunts GL off: no due, no alert, instalments paid by the owner's). Premium: a provision for one vehicle, owed on and paid by that vehicle's collections only; Planning page — cash projection over 3/6/12 months in three scenarios (editable assumptions), break-even per worked day, ROI and payback of each vehicle, fleet expansion simulation, financing offers with effective rate. Profile page redone. See `docs/saas/adr-013-loans-funding-vehicle-provisions-planning.md` |
| Not yet | Opening entries of debts and driver deposits, PDF documents, Mobile Money payouts (Standard, needs provider APIs), TOTP, GU Pay |

## Run it locally

Prerequisites: JDK 25, Maven 3.9+, Node 22+, pnpm (`corepack enable pnpm`), Docker.

```bash
# 1. The subscription library, once (and after every change to it)
cd gu-subscription && mvn clean install

# 2. PostgreSQL + Mailpit (catches every e-mail: http://localhost:8025)
cd fms && docker compose up -d

# 3. API (dev profile by default)
mvn -pl fms-server -am spring-boot:run
#    Flyway V1..V15 · JobRunr creates its tables (schema jobrunr) and its 3 recurring jobs
#    dev: placeholder prices + demo owner · jobs dashboard http://localhost:8000/dashboard

# 4. Web
pnpm install
pnpm web            # http://localhost:5173 (proxies /api to :8080)
```

Demo account (dev only): `proprietaire@fms.local` / `demo-fms-2026` (organisation with a 15-day trial).
To try the whole flow, sign up with any address at http://localhost:5173/inscription and open the link in Mailpit.

**Database created with the first version of this slice (Quartz, V3__quartz.sql)?** V3 and V4 changed before any
release, so Flyway refuses that database (checksum mismatch). Recreate it: `docker compose down -v && docker compose up -d`.

### Production environment

| Variable | Meaning |
|---|---|
| `SPRING_PROFILES_ACTIVE=prod` | never `dev` (fixed keys, simulated payments, demo account) |
| `FMS_DB_URL`, `FMS_DB_USER`, `FMS_DB_PASSWORD` | PostgreSQL |
| `FMS_JWT_SECRET`, `FMS_TOKEN_SECRET` | two **different** keys: `openssl rand -base64 48` each. Start refused without them |
| `FMS_WEB_URL` | public address of the web app (links in e-mails) |
| `FMS_MAIL_HOST`, `FMS_MAIL_PORT`, `FMS_MAIL_USER`, `FMS_MAIL_PASSWORD`, `FMS_MAIL_FROM` | SMTP relay (STARTTLS required) |
| `FMS_FORWARD_HEADERS=native` | behind the reverse proxy, so client IPs are recorded |
| `FMS_JOBS_DASHBOARD` (default `false`), `FMS_JOBS_DASHBOARD_USER`, `FMS_JOBS_DASHBOARD_PASSWORD`, `FMS_JOBS_DASHBOARD_PORT` (8000) | JobRunr dashboard. Start refused if on without user and password; never expose its port to the internet (VPN / SSH tunnel) |

The reverse proxy must serve HTTPS (Secure cookie) and limit `/api/auth/*` per IP (e.g. nginx `limit_req`).

## API

### Sign-in (public, `/api/auth`)

| Method | Path | Answer |
|---|---|---|
| POST | `signup` `{organisationName, fullName, email, phone, password}` | 202 `{email}` — same answer for a known address |
| POST | `signup/resend` `{email}` | 202 |
| POST | `signup/verify` `{token}` | 200 SignInView + refresh cookie (organisation and owner created) |
| POST | `login` `{email, password}` | 200 `AUTHENTICATED` (+ cookie) or `CODE_REQUIRED` with `challenge` |
| POST | `login/code` `{challengeId, code}` · `login/code/resend` `{challengeId}` | SignInView · challenge |
| POST | `refresh` · `logout` (header `X-Requested-With` required) | SignInView + rotated cookie · 204. `refresh`: 401 `session_idle_timeout` past the inactivity delay + 2 min |
| POST | `activity` (refresh cookie, header `X-Requested-With`) | 204 — the web sends it at most once a minute while the user works; 401 once the session is closed |
| POST | `password/forgot` `{email}` · `password/reset` `{token, password}` | 202 · 204 (all sessions closed) |
| GET | `invitation?token=` | `{email, role, organisationName, invitedBy, expiresAt}` of an open invitation; `token_invalid` / `token_expired` |
| POST | `invitation/accept` `{token, fullName, phone, password}` | 200 SignInView + refresh cookie (account and membership created, the click proved the address) |
| POST | `email/confirm` `{token}` | 204 — new address of a profile confirmed; the old address is told; works signed in or not |

Every other `/api` call needs `Authorization: Bearer <accessToken>`.

### Account and subscription choice

| Method | Path | Notes |
|---|---|---|
| GET | `/api/me` | user, role, organisation, 2FA state |
| POST | `/api/me/two-factor/enable` `{password}` → `/confirm` `{challengeId, code}` · `/disable` `{password}` | other sessions closed, e-mail notification |
| GET | `/api/billing/options` | owner only: trial availability, payment methods, checkout mode, preference |
| POST | `/api/billing/trial` `{autoRenew, plan, billingCycle, paymentMethod, payerPhone}` | owner only; 409 `subscription_exists` |
| POST | `/api/billing/checkout` `{plan, billingCycle, paymentMethod, payerPhone}` | owner only; `PAID` (dev) / `REDIRECT` (GU Pay) / 503 `payment_unavailable` |
| PUT | `/api/billing/preference` `{autoRenew, …, version}` | owner only; automatic payment on/off |
| GET | `/api/subscription/current`, `/usage`, `/plans`, `/invoices`, `/history` | gu-subscription |
| GET/POST/PUT | `/api/vehicles` | owner and fleet manager write (`ModuleArea.FLEET`); the repair threshold needs `repair_threshold` (Standard) to be set or changed |

### Team (owner only — ADR SaaS-008)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/team` | members, open and expired invitations, `seatsUsed` (active members + open invitations), `seatsMax` (plan's `users`, null = unlimited), `canInvite` |
| GET | `/api/team/activity?userId=` | security trail of the organisation's members (200 latest), or of one member |
| POST | `/api/team/invitations` `{email, role}` | role FLEET_MANAGER, CASHIER or ACCOUNTANT; 7-day link e-mailed; `team.email.hasAccount`, `team.email.alreadyInvited`; 403 `limit_exceeded` past the plan's `users` |
| POST | `/api/team/invitations/{id}/resend` · `/cancel` | new link (limit checked again if it had expired) · seat freed |
| PUT | `/api/team/members/{userId}/role` `{role}` | the member's sessions are closed; never the owner (`team.owner.locked`) |
| POST | `/api/team/members/{userId}/disable` · `/enable` | disable closes every session; enable checks the limit |

### Profile (every member, for himself — ADR SaaS-008)

| Method | Path | Notes |
|---|---|---|
| GET/PUT | `/api/profile` · `{fullName, phone}` | name, phone, role, 2FA state, `pendingEmail` |
| POST | `/api/profile/password` `{currentPassword, newPassword}` | 204; the other devices are signed out, e-mail notification; `profile.password.wrong` / `.same` |
| POST | `/api/profile/email` `{email, password}` · `/email/cancel` | link sent to the new address (valid as long as a password-reset link); `profile.email.same` / `.taken` |
| GET | `/api/profile/sessions` | signed-in devices: `{id, device, ipAddress, signedInAt, lastActivityAt, current}` |
| POST | `/api/profile/sessions/{id}/sign-out` · `/sessions/sign-out-others` | 204 · `{signedOut}`; not the current device (`profile.session.current`) |
| GET | `/api/profile/activity` | own security trail (100 latest) |

### Fleet modules (every member reads; owner and fleet manager write — ADR SaaS-005)

| Method | Path | Notes |
|---|---|---|
| GET/POST/PUT | `/api/drivers` (`?q=&status=`) | never deleted; LEFT refused while assignments are open (`driver.status.openAssignments`) |
| GET/POST/PUT | `/api/assignments` (`?driverId=` or `?vehicleId=`) | never deleted (end date); driver, vehicle and role fixed; overlaps refused (`AssignmentRules`) |
| GET/POST/PUT | `/api/maintenance/plans` | due date and status computed on read (interventions, service date, Settings › Fleet delays) |
| GET/POST/PUT | `/api/maintenance/events` · POST `/api/maintenance/events/{id}/cancel` `{version, reason}` | never deleted; a cancelled intervention is frozen; mileage raises the vehicle's |
| GET | `/api/maintenance/repairs` | accumulated repairs per vehicle; threshold, share and level only with `repair_threshold` |
| GET | `/api/documents/compliance` · `/api/documents?subject=&ownerId=&typeId=` (history) | |
| POST/PUT/DELETE | `/api/documents` · `/{id}` · POST `/{id}/renew` | DELETE `?version=n`: current document only, its predecessor becomes current |
| POST/GET/DELETE | `/api/documents/{id}/files?name=` (raw PDF/PNG/JPEG body, 10 MB) · `/api/documents/files/{fileId}` | counted against `storage_mb`; read through the API only |
| GET | `/api/alerts` | per member: `canFix`, `blocking`, `outOfService` |
| POST | `/api/alerts/out-of-service` `{key}` | current critical alert only: vehicle IMMOBILISED / UNDER_MAINTENANCE, driver SUSPENDED |

### Settings (every member reads; who writes: `SettingsSection`)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/settings/access` | sections and modules (`modules.FLEET`, `CASH`, `TREASURY`, `TREASURY_CONTROL`, `PAYROLL`, `PAYROLL_CONTROL`, `LOANS`) the user may change (`editable`, `reason` ROLE / SUBSCRIPTION), gated features with `availableIn` |
| GET/PUT | `/api/settings/operations` · `/company` · `/regional` · `/fleet` · `/collection-policy` · `/its` · `/recoveries` | forms; PUT carries the loaded `version` (409 `stale_data`) |
| GET/PUT | `/api/settings/security` `{version, idleTimeoutMinutes}` | owner only; 5–60 min, 30 by default; applies to every member (ADR SaaS-004) |
| GET/PUT | `/api/settings/funds` `{version, loansFunded}` | owner, `fund_accounting`; true by default; false switches the Emprunts GL off in the same transaction (ADR SaaS-013 #1) |
| GET/PUT | `/api/settings/planning` `{version, prudentCollections, prudentCosts, baseCollections, baseCosts, optimisticCollections, optimisticCosts}` | owner and accountant, `advanced_forecasting` to change; percent 0–300, 2 decimals (`planning.assumption.range`); defaults 85/110, 100/100, 110/95 |
| GET/PUT/DELETE | `/api/settings/company/logo` | raw PNG/JPEG body, 2 MB; read through the API only |
| GET/POST/PUT/DELETE | `/api/vehicle-categories` · `/api/document-types` · `/api/maintenance-types` · `/api/transaction-categories` | DELETE `?version=n`: 422 `reference.inUse` while used, `reference.systemLocked` for system items |
| GET/POST/PUT | `/api/payroll-contributions` · `/api/its-bands` (+ GET `/incomplete`) · `/api/allocation-rules` | never deleted (dated rows, deactivation); an allocation rule carries `vehicleId` (null = the whole fleet; set or changed with `vehicle_provisions`, `allocation.vehicle.unknown`) |

### Treasury (every member reads — ADR SaaS-006)

Amounts in minor units of the organisation currency; dates `yyyy-MM-dd`. Writers: `CASH` = owner, cashier;
`TREASURY` = owner, cashier, accountant; `TREASURY_CONTROL` = owner. Nothing is ever deleted.

| Method | Path | Notes |
|---|---|---|
| GET/POST/PUT | `/api/accounts` · `/{id}` `{version, name, type, openingBalance, openingDate, includedInConsolidated, overdraftAllowed, active, notes}` | `TREASURY_CONTROL`; GET gives balances and the consolidated cash; opening balance, date and type fixed once the account has movements |
| GET | `/api/transactions?from=&to=&accountId=&direction=&categoryId=&vehicleId=` | entries of the period, totals without internal transfers, `reversalRefusal` per row |
| POST | `/api/transactions` `{date, direction, categoryId, accountId, amount, vehicleId, driverId, label, reference, fundId}` | `TREASURY`; direct-entry categories only; balance never negative at the end of a day (overdraft: bank / other). `fundId` (funds, outflows): null = the category's fund, else the owner's; `0` = the owner's; an id = that fund — chosen by owner and accountant only (`fund.choice.role`) |
| POST | `/api/transactions/{id}/reverse` `{reason}` | `TREASURY_CONTROL`; opposite entry dated today. A transfer is reversed as a whole, a salary payment puts its payslip back to validated, an advance also leaves the driver account, an instalment payment reverses the whole instalment; refused for a collection (credit note), a closing difference (reopen) and a loan disbursement (cancel the loan) |
| GET/POST | `/api/transfers?from=&to=` · `{date, fromAccountId, toAccountId, amount, fee, label, reference}` | `TREASURY`; the fee is a separate expense on the source |
| POST | `/api/transfers/{id}/reverse` `{reason}` | `TREASURY_CONTROL` |
| GET/POST | `/api/collections?from=&to=&driverId=` · `{version, date, driverId, vehicleId, accountId, amount, notes}` | `CASH` |
| PUT | `/api/collections/{id}` `{version, …, reason}` | today's collection only, before the driver's daily point and the account's closing |
| POST | `/api/collections/{id}/credit-note` `{reason}` | `CASH`; whole amount, dated today |
| GET | `/api/collections/calendar?from=&to=` | 93 days at most; rows per driver, cells per day, indicators |
| GET/POST | `/api/daily-points?date=` · `{date, decisions: [{driverId, situation, reason}]}` | `CASH`; validation freezes the day of the drivers not pointed yet |
| GET/POST | `/api/closings` · `/history?accountId=` · `{accountId, periodEnd, actual, explanation, count: [{kind, value, quantity}]}` | `CASH`; in order, once the period is over and its points validated. Rows carry `countable`, `countRequired`, `denominations`; a cash account in XAF is counted in notes (NOTE) and coins (COIN), the total being the actual balance; one closing without count is tolerated, not two in a row (`closing.count.*`). History: `count` per closing |
| POST | `/api/closings/{id}/reopen` `{reason}` | `TREASURY_CONTROL`; last closing of the account only |
| GET | `/api/driver-accounts` · `/{driverId}/movements` | what each driver owes (shortages, advances, other debts) |
| POST | `/api/driver-accounts/{driverId}/adjustments` `{date, rubric, amount, label}` | `TREASURY_CONTROL` |
| GET/POST | `/api/maintenance/events/{id}/payments` · `{accountId, date, amount, reference}` | `TREASURY`; never beyond the cost |

### Payroll, loans, dashboard (ADR SaaS-007)

Writers: `PAYROLL` = owner, accountant (they are also the only readers of the payslips); `PAYROLL_CONTROL` = owner;
`LOANS` = owner, accountant. Periods `yyyy-MM`.

| Method | Path | Notes |
|---|---|---|
| GET | `/api/payroll?period=` | payslips of the month (driver or employee: `driverId` / `employeeId`, `payeeName`, `jobTitle`) and their totals, `firstMonth` (month of the start date), `preparable`; drafts are computed at each read (`fixedDays` / `monthDays`: fixed salary prorated the first month) |
| POST | `/api/payroll/prepare` `{period}` | `PAYROLL`; a draft per active driver (or driver who paid in the month) and per employee employed in the month |
| GET/POST/PUT | `/api/employees` · `/{id}` `{version, lastName, firstName, jobTitle, phone, userId, hireDate, endDate, status, monthlySalary, cnssSubject, cnssNumber, itsSubject, maritalStatus, dependentChildren, notes}` | `PAYROLL` (read and write); employees other than drivers, fixed monthly salary, same contributions and ITS as the drivers, no recoveries; `userId`: optional member (owner included), one record per member; no DELETE (end date + INACTIVE) |
| GET | `/api/employees/members` | `PAYROLL`; members a record can be linked to, with `employeeId` already linked |
| GET/PUT | `/api/payroll/{id}` `{version, adjustment, adjustmentReason, advanceRecovered, shortageRecovered, otherDebtRecovered, recoveryNote}` | `PAYROLL`; draft only; saves only these choices; a recovery can only be lowered (note required); null keeps the proposal |
| POST | `/api/payroll/{id}/validate` `{expectedGross, expectedNetPayable}` | `PAYROLL_CONTROL`; the figures confirmed on screen: if the live figures differ, 422 `payroll.changedReview` |
| POST | `/api/payroll/{id}/pay` `{accountId, date, reference}` | `PAYROLL_CONTROL`; payment made outside the application → outflow "Net salaries paid" |
| POST | `/api/payroll/{id}/reverse-payment` · `/cancel` `{reason}` | `PAYROLL_CONTROL`; cancel: draft or validated not paid (recoveries given back) |
| GET/POST | `/api/advances` · `{driverId, accountId, date, amount, label}` | `TREASURY`; advance = outflow + debt on the driver account |
| POST | `/api/advances/repayments` `{driverId, accountId, date, amount, label}` | `TREASURY`; never more than the advance due |
| GET | `/api/loans` · `/{id}` | totals (outstanding, overdue, due soon) · loan with its schedule |
| POST | `/api/loans/preview` (LoanRequest) | schedule of the terms being typed, nothing recorded |
| POST/PUT | `/api/loans` · `/{id}` `{version, lender, reference, purpose, principal, annualRate, termCount, frequency, firstDueDate, insurancePerInstalment, bankInstalment, upfrontFees, disbursementDate, disbursementAccountId, notes, vehicleIds}` | `LOANS`; terms fixed once an instalment is paid or settled; the disbursement is posted once: inflow of the principal, then outflow of `upfrontFees` (fees and insurance withheld by the bank, category `LOAN_FEES`; never added to the instalments; fixed once posted) |
| POST | `/api/loans/instalments/{id}/pay` `{accountId, date, reference, fromOwner}` | `TREASURY`; in order; principal, interest and insurance outflows; with funds and `advanced_loans`, paid by the loan's fund, or by the owner's with `fromOwner: true` |
| POST | `/api/loans/instalments/{id}/reverse` `{reason}` | `TREASURY_CONTROL`; latest payment first |
| POST | `/api/loans/{id}/settle-before-start` `{upToSeq}` · `/undo-settlements` `{reason}` · `/cancel` `{reason}` | `TREASURY_CONTROL`; opening entry of a loan already running · cancel: no instalment paid, disbursement reversed |
| GET | `/api/dashboard?month=` | one month (the current one without `month`); `sections` of the member's role (owner, accountant: all; cashier: TODAY, COLLECTIONS, ACCOUNTS; fleet manager: FLEET, VEHICLES, ALERTS), the others null; read in aggregates (GROUP BY month, category, nature, direction, vehicle); categories: six lines per side then "others", the employer cost ranked among the expenses |

### Envelopes and Standard reports (ADR SaaS-009, SaaS-010)

Readers: owner and accountant (`FUNDS`); transfers: owner (`TREASURY_CONTROL`); category links: editors of the
provisions (owner, accountant). Each endpoint needs its feature (403 `feature_not_entitled` with `availableIn`), except
the read of the envelopes: without `fund_accounting` it answers `enabled: false`, the history and the month's plan.

| Method | Path | Notes |
|---|---|---|
| GET | `/api/funds/status` | owner and accountant; `{enabled, history, frozenOn}`: open (Standard), frozen (Basic, envelopes used before: read only, latest movement on `frozenOn`) or locked (Basic, never used: `/api/funds`, entries and gaps refused with the `fund_accounting` error) |
| GET | `/api/funds?month=yyyy-MM` | `ownerNumber` (10400), consolidated cash, `reserved` (Σ envelopes), `owner` (consolidated − reserved), `backlog` (owed, not received); each envelope (kinds PAYROLL, TAX, LOAN — one for every loan, PROVISION) with its GL `number` (5 digits, never changes), its balance, the month's `owed` / `allocated` / `spent` / `transferred` / `regularised`, its `backlog`, `negative`, its categories, `parts` (Emprunts: each loan's owed, allocated, spent, balance, backlog); `plan` (what to set aside this month, Standard only; empty when frozen); outflow categories with their envelope |
| GET | `/api/funds/{id}/entries?from=&to=` | movements: ALLOCATION (+, `basis` = text key), SPENDING (−, `transactionId`), REVERSAL (+), TRANSFER (±, `peerName` / `withOwner`), WITHHOLDING (± Salaries ↔ Taxes), RELEASE (− surplus to the owner) |
| GET | `/api/funds/day?date=` | `fund_accounting`; every active GL of the day: `owed` (what it needs from the day) = `allocated` (validated, written) + `pending` (collections not validated yet, simulated) + `remaining` (still owed afterwards); `parts`: the loans of the Emprunts GL with the same figures; per driver: commission, charges, rest |
| GET | `/api/funds/gaps?from=yyyy-MM&to=yyyy-MM` | gaps register: per payslip and envelope, estimated, actual, gap (information only); `cancelled` for a cancelled payslip |
| POST | `/api/funds/transfers` `{fromFundId, toFundId, amount, label}` | `fund_accounting`; null = the owner's; never more than the source holds (`fund.transfer.insufficient`); no money moves between accounts |
| PUT | `/api/funds/rules/{ruleId}/categories` `{categoryIds}` | `fund_accounting`; outflow categories paid by this provision's envelope by default, taken from another one if needed (`/api/funds/{id}/categories` removed in V13) |
| PUT | `/api/funds/cover/{categoryId}` `{fundId}` | `fund_accounting`; the GL that pays one category (null = the owner's, 10400); system categories included (only their GL changes); any GL, Emprunts included |
| GET/POST/PUT/DELETE | `/api/company-taxes` · `/{id}` `{version, name, amount, periodicity, active, notes}` | Settings `PAYROLL` (owner, accountant); every plan; MONTHLY / QUARTERLY / YEARLY; amount per period |
| GET | `/api/reports/vehicles?from=yyyy-MM&to=yyyy-MM` | `vehicle_profitability`; per vehicle: revenue, operating costs, repairs, salaries (driver employer cost split by collections), financial charges, profit, principal repaid, cash, margin, payback on the purchase price |
| GET | `/api/reports/drivers?from=&to=` | `driver_comparison`; ≤ 366 days, may end in the future (projection at the current rate); rate, regularity (full ÷ worked days), days per state, rank |
| GET | `/api/reports/comparison?month=yyyy-MM` | `period_comparison`; the month against the same month last year, year to date against last year's, 24-month series, operating categories |
| GET | `/api/reports/forecast` | `cash_forecast`; today → end of the month → end of next month: planned collections × recovery rate of the last 90 days, salaries, due instalments, usual expenses (3-month average); verdict ENOUGH / TIGHT (< 10 % of the outflows) / SHORT |
| GET | `/api/reports/loans/{id}` | `advanced_loans`; paid and remaining principal, interest, insurance, next due, the loan's fund and its cover of the next instalment |

### Planning (Premium, owner and accountant — ADR SaaS-013)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/planning/forecast?horizon=3\|6\|12` | `advanced_forecasting`; `opening` (consolidated cash), `rateBp`, `monthlyExpenses`, `inputs` per month (planned, weighted collections, salaries, operating, loans), `assumptions`, `scenarios[]` {scenario, rows {month, collections, salaries, operating, loans, net, closing}, minimum, firstNegative, closing}, `reserved` (envelopes) |
| GET | `/api/planning/vehicles` | `vehicle_economics`; window `from`/`to` (last 3 full months, `partial` = current month), `since`; rows: averageDaily, breakEvenDaily, cashBreakEvenDaily, daysPerMonth, monthlyProfit, monthlyContribution (before financing), lifetimeProfit, purchasePrice, roiBp, annualRoiBp, recovered, monthsToPayback, signals (REPAIR_THRESHOLD, LOSS_MAKING, BELOW_BREAK_EVEN, NO_PAYBACK) |
| POST | `/api/planning/expansion` `{vehicles: [{label, count, price, downPayment, annualRate, loanMonths, fees, monthlyInsurance, dailyCollection, daysPerMonth, commission, fixedSalary, monthlyCosts}], horizon}` | `fleet_simulation`; 1–10 types, horizon 12–60; per scenario: rows {index, month, collections, driver, costs, instalments, purchase, net, cumulative, fleetNet, closing}, investment, monthlyNet, paybackMonth, minimum, firstNegative; closing only over the fleet's projection (`fleetMonths`) |
| POST | `/api/planning/financing` `{offers: [{label, amount, annualRate, months, fees, monthlyInsurance}], contribution}` | `financing_analysis`; 1–4 offers; payment, received, interest, insurance, cost of credit, effective annual rate (fees and insurance included), coverage and margin when `contribution` is given; `cheapest`, `lowestRate` |

### Errors (RFC 9457, branch on `code`)

| `code` | HTTP | Meaning |
|---|---|---|
| `validation_failed` | 422 | `errors: [{field, messageKey, args}]` — keys from `fms-domain`, translated by each client |
| `invalid_credentials` / `email_not_verified` / `account_disabled` | 401 / 403 / 403 | sign-in refused |
| `account_locked` | 423 | `retryAfterSeconds` (+ `Retry-After`) |
| `code_invalid` / `code_expired` | 400 / 410 | `attemptsLeft` |
| `too_soon` / `too_many_codes` | 429 | e-mail asked again too early / too often |
| `token_invalid` / `token_expired` | 400 / 410 | e-mail link |
| `authentication_required` / `session_invalid` / `refresh_race` | 401 | the web refreshes once, then signs out (race: retry) |
| `session_idle_timeout` | 401 | no activity for longer than the organisation's delay: signed out, sign-in page explains why |
| `access_denied` | 403 | role (subscription: owner only) |
| `server_busy` / `payment_unavailable` | 503 | |
| `stale_data` · `not_found` · `malformed_request` | 409 · 404 · 400 | |
| `no_subscription` · `subscription_inactive` · `limit_exceeded` · `feature_not_entitled` · `subscription_exists` | 402 · 402 · 403 · 403 · 409 | gu-subscription |

## How the code is organised

```
fms-server/src/main/java/com/globalunderscore/fms/server
├── platform/security   SecurityConfig (JWT, roles), AccessTokens, SecretTokens (HMAC), PasswordHasher (Argon2id,
│                       bounded), TenantContextFilter, ProblemResponses, SecurityProperties, ClientInfo
├── platform/mail       MailOutbox (transactional), EmailDispatcher (JobRunr job: send + retry), OutboundEmailEntity,
│                       EmailTemplates (fr)
├── platform/jobs       @Recurring jobs: EmailDispatchJob (catch-up), SecurityCleanupJob, SubscriptionMaintenanceJob;
│                       JobsDashboardGuard
├── platform/tenant     TenantContext (filled from the access token)
├── platform/audit      AuditLog → AuditLogEntity (jsonb snapshots, immutable)
├── platform/error      ApiProblemHandler, NotFoundException, StaleDataException
├── account             SignupService, AuthService, PasswordResetService, TwoFactorService, Sessions (refresh
│   │                   rotation), EmailCodes, LoginFailures, SecurityEvents, *Entity + *Repository per table
│   └── api             AuthController (public), MeController, RefreshCookie, requests/views
├── billing             OnboardingService (trial, checkout, preference), CheckoutGateway,
│   │                   SimulatedCheckoutGateway (dev only), BillingPreferenceEntity + repository
│   └── api             BillingController (owner only)
├── platform/crud       ReferenceService + ReferenceController (generic create/update/delete of a reference list),
│                       TenantEntity, TenantRepository, CrudContext, Inputs
├── platform/files      StoredFileEntity (files in the database, no public URL), ImageKind
├── organisation        OrganisationEntity (country, currency, time zone, version), OrganisationService,
│                       OrganisationDefaults (delivered settings of a new organisation)
├── settings            SettingsSection (rights of the roles), SettingsAccess (role + subscription + features),
│   │                   SettingsStore (key → text, versioned per form), SettingsFormService (generic form) and the
│   │                   forms: Operations, Company (logo), Regional, FleetPreferences, CollectionPolicy, ItsSettings,
│   │                   RecoveryPolicy
│   └── api             SettingsController, forms
├── document · maintenance · finance · payroll · allocation
│                       one ReferenceService + controller per list (document types, maintenance types, transaction
│                       categories, contributions, ITS bands, provisions with AllocationPlanRules)
├── finance             Ledger (only writer of the cash ledger), BalanceGuard, accounts, transfers, transactions,
│                       closings, ReversalHandler (reversal of module entries), TreasuryHistory
├── collection          collections, credit notes, daily points, driver accounts, collection calendar
├── payroll             PayrollService (payslips), AdvanceService, PayrollReversals
├── loan                LoanService (schedule, disbursement, instalments, opening entries)
├── dashboard           DashboardService, DashboardFigures (pure aggregations)
├── employee            EmployeeService (employees other than drivers, optional member link)
├── fund                FundService (envelopes: dues and share-out at the daily point and on mileage, payslip
│                       regularisation, spending through LedgerListener, transfers, alerts, day split, month's plan),
│                       FundChoice (envelope chosen for one posting), CompanyTaxService
├── report              ReportService (Standard reports, aggregates only)
├── planning            PlanningService (Premium cash projection, vehicle economics, expansion, financing),
│                       PlanningAssumptionsService (scenario assumptions)
├── subscription        FmsSubscriberResolver, ActiveVehiclesMeter, FmsFeatures (gated feature keys)
├── vehicle             categories now editable; threshold gated by repair_threshold
└── dev                 DevDataInitializer (dev profile only)
```

Rule for every module, same as `features/vehicle` on the desktop: the JPA entity only stores; the service converts to
the `fms-domain` record, runs the domain rules, adds the database checks, and writes the audit row in the same
transaction. Persistence is Spring Data JPA everywhere. A row that changes under concurrent requests (failed-login
counter, codes, refresh tokens, reset links, outbox rows) is loaded first with `@Lock(PESSIMISTIC_WRITE)` and then
changed through the entity; revocations and cleanups are JPQL bulk statements. Two native queries: the sign-up upsert
(`INSERT ... ON CONFLICT`) and the call of the V5 function that seeds a new organisation's settings (one definition of
the defaults, shared with the migration). Not JPA, on purpose: gu-subscription's own JDBC, and JobRunr's tables.

## Verification status of this slice

| Part | How it was checked |
|---|---|
| `fms-server` Java | Slice 3: the new and changed classes compiled (JDK 21, `-Xlint:all`, no warning) with the real `fms-domain` and `gu-subscription-core` and stand-ins for the Spring / JPA / Hibernate / Security APIs (no Maven Central access here); the account, billing, mail and jobs packages were not recompiled (only a field type changed in SignupService and DevDataInitializer). New unit tests run (allocation plan rule, role rights, rest days, image detection) with the domain's 109 tests. **Not compiled against Spring Boot 4.2, not started**: entity mappings and derived queries are first checked at startup |
| Payroll, loans, dashboard | Stand-in compilation of the whole server; 170 unit tests (domain and server); V9 applied on PostgreSQL 16 with 28 refusals checked (`src/test/resources/db/checks/v9-safety-nets.sql`) and the V8 checks re-run; web screens checked in Chrome against a mock as owner and cashier. Not started on Spring Boot |
| Team, profile, cash count, dashboard (V10) | Stand-in compilation of the whole server; 188 unit tests (domain and server); V10 applied on PostgreSQL 16 with its refusals checked (`src/test/resources/db/checks/v10-safety-nets.sql`) and the aggregate queries run; web checked in Chrome against a mock (owner, cashier, fleet manager; 1440 px light and dark, 390 px). Not started on Spring Boot |
| Employees, funds, Standard reports (V11) | Stand-in compilation of the whole server; 206 unit tests (domain and server); V11 applied on PostgreSQL 16 with 31 refusals checked (`src/test/resources/db/checks/v11-safety-nets.sql`) and the report queries run; web checked in Chrome against a mock (Basic and Standard; 1440 px and 390 px). Not started on Spring Boot |
| Envelopes to the point (V12) | Stand-in compilation of the whole server; 210 unit tests (domain and server); V12 applied on PostgreSQL 16 (database recreated V1→V12) with 22 refusals checked (`src/test/resources/db/checks/v12-safety-nets.sql`), V11 checks re-run, share-out queries run; web checked in Chrome against a mock (Basic and Standard). Not started on Spring Boot |
| GL numbers, loan fees (V13) | Stand-in compilation of the whole server; 213 unit tests (domain and server); database recreated V1→V13 on PostgreSQL 16 with 14 refusals checked (`src/test/resources/db/checks/v13-safety-nets.sql`; the V12 checks predate the GL number and no longer run as is); web checked in Chrome against a mock. Not started on Spring Boot |
| One Emprunts GL (V14) | Stand-in compilation of the whole server; 214 unit tests; V14 run on a database with two loan GLs (merged, loans kept, default categories linked), V1→V14 on a fresh PostgreSQL 16, 8 refusals checked (`src/test/resources/db/checks/v14-safety-nets.sql`; the V13 checks predate the single GL); web checked in Chrome against a mock. Not started on Spring Boot |
| Loans switch, vehicle provisions, planning (V15) | Stand-in compilation of the whole server; 227 unit tests (12 new for the planning arithmetic, 1 for vehicle provisions, values computed by hand or in Python); V15 applied on PostgreSQL 16 (fresh V1→V15 and on the V14 fixture) with 2 refusals checked (`src/test/resources/db/checks/v15-safety-nets.sql`); the worked-days query run on sample rows; web checked in Chrome against a mock (planning tabs, profile at 1440 px and 390 px, provisions). Not started on Spring Boot |
| Migrations | V1–V5 applied on PostgreSQL 16; V5's seed function run twice (second run inserts nothing); system-category trigger, single open ITS band, allocation value check, case-insensitive unique names, file size check exercised |
| `apps/web` | `tsc` strict, `vite build`, unit tests; settings screens checked in Chrome (1360 px and 390 px) against a mock of this API, as owner on Basic and as fleet manager on Standard |

First thing to do: `mvn -pl fms-server -am verify`, then start it and send me any error. Likely spots if Boot 4.2
differs from what was assumed: the `HttpSecurity` lambdas in `SecurityConfig`, the BouncyCastle version in the pom,
a column type reported by Hibernate's schema validation at startup.
