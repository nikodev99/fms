# ADR SaaS-006 — Accounts, transfers, transactions, collections, daily point, closings, payment of interventions

Date: 08/12/2026 · Status: accepted · Code: `fms-server` 0.3.0-SNAPSHOT (Flyway V8), `apps/web` 0.3.0

## Context
The owner asked for the cash desk ("Caisse du jour"), the collections ("Versements") and the transactions. All three
rest on treasury accounts, which the SaaS did not have yet. The desktop (ADR desktop-003, desktop-005) and the shared
domain (`AccountRules`, `TransactionRules`, `TransferRules`, `ClosingRules`, `ClosingPeriod`, `CollectionRules`,
`DailyPointRules`, `CollectionCalendar`, `LedgerRules`, `DriverBalance`) already define every rule: the SaaS ports
them, it does not invent new ones (§3).

Decided with the owner the same day: (1) accounts and internal transfers come with this step; (2) also included:
driver accounts, the collection calendar, payment of interventions with the "unpaid after 24 h" alert, and the cash
alerts (daily points, late closings); (3) rights: the cashier and the owner run the cash desk, the accountant also
records transactions and transfers, the owner alone controls (accounts, reversals, reopening); (4) opening entries
and driver deposits come later, with payroll.

## Decisions

| # | Decision | Reason | Consequence |
|---|---|---|---|
| 1 | One cash ledger `financial_transaction`; balances never stored (opening balance + movements). `Ledger` is the only writer: rules of the domain, category of the right direction, active account, date neither before the start date or the account's opening nor in a closed period, balance never negative at the end of any day from the entry on (unless overdraft, bank or "other" only), nature copied from the category, audit. The account row is locked (`SELECT … FOR UPDATE`) before the balance check | Desktop ADR-003 #5; two cashiers must not both spend the last franc | Every module (collections, transfers, closings, payments) posts through it |
| 2 | Flyway V8 repeats the essential rules in PostgreSQL: no delete anywhere; recorded entry immutable except today's collection (amount, account, vehicle, driver, label) and the reversal link (once); nature and direction checked against the category; nothing before the start date (`fms_start_date`) or the account's opening; nothing dated in a closed period except the closing's own difference; closing figures frozen (only CLOSED → REOPENED); daily points and driver-account movements insert-only; a credited collection and a credit note frozen; account opening balance, date and type frozen once it has movements; payment of an intervention never beyond its cost, paid intervention never cancelled nor its cost below what was paid | Instructions §15; a bug or a direct SQL change cannot break financial history | 26 refusals checked on PostgreSQL 16 (`fms-server/src/test/resources/db/checks/v8-safety-nets.sql`) |
| 3 | Delivered accounts (Caisse, MTN Mobile Money, Airtel Money, balance 0) seeded at organisation creation (`fms_seed_organisation_treasury`, also run for existing organisations), opened at the start date or today. When the start date is chosen or changed, an account without movements opening after it is moved to it | The owner chooses the start date after creating the organisation; the opening balance is the balance at the start date (desktop ADR-005 #1) | `OperationsSettingsService.afterWrite` → `TreasuryHistory.alignOpeningDates` |
| 4 | Start date frozen once a closing exists; never moved after the first recorded operation (transaction, collection, daily point, closing) | Desktop ADR-005 #1 (opening entries and loans will freeze it too when their modules come) | `startLocked` / `firstRecordDate` now read the treasury |
| 5 | Reversal, never edition: an opposite entry dated today, linked both ways. From the Transactions screen (owner): direct entries and payments of interventions as is, a transfer as a whole (inflow first); a collection is cancelled by a credit note (cash desk), a closing difference by reopening the closing, never from the ledger | Desktop ADR-003 #7-#8 | `reversalRefusal` tells the web why a line cannot be reversed |
| 6 | Collections: always attributed to the driver who paid and the vehicle concerned (proposed from his assignment of the day, changeable). Today's collection changeable with a reason until the driver's daily point and the account's closing; otherwise a credit note (whole amount, dated today). A collection or a credit note dated a pointed day gives a regularisation on the driver's account | Instructions §4.3; desktop ADR-003 #10-#11 | `lockReason` tells the web why a collection is frozen |
| 7 | Daily point per driver and day: expected = sum of his active assignments' expected amounts (nothing on a rest day, before the start date, before the vehicle's service date), 0 if exempted (reason required, proposed when the vehicle is immobilised or under maintenance); received = collections − credit notes dated that day. Validation freezes them and posts the difference to the SHORTAGE rubric; only the drivers not pointed yet are validated; one validation at a time per organisation | Desktop ADR-003 #11, ADR-005 #2 | `DailyPointPlanner` (pure, tested) |
| 8 | Closings per account and per period (day, week, month), in order from max(start date, account opening); a period is closed once over and with all its daily points validated; the difference is explained and posted as cash surplus / shortage on the period's last day; the closing locks the account through that day; only the last closing is reopened (owner), its difference reversed on the same date | Desktop ADR-003 #13, ADR-005 #3 | `ClosingSchedule` (pure, tested); "Close" is disabled while points are pending |
| 9 | Internal transfers: an outflow of the source and an inflow of the destination, nature TRANSFER (neutral for the consolidated cash and the result), the fee a separate expense "Bank and Mobile Money fees" on the source | Instructions §4.5 | Excluded from the inflows / outflows totals of the Transactions screen |
| 10 | Payment of an intervention (completes ADR SaaS-005 #4): outflow "Maintenance and repairs" linked to it, one or several, never beyond the cost; unpaid intervention: warning at once, critical (blocking) 24 hours after it was recorded, for the members who can pay it | Desktop ADR-005 #4 | `MaintenanceEventView.paid` / `remaining`; the cash desk pays from the intervention, which is read-only for it |
| 11 | Rights (`ModuleArea`): CASH = owner, cashier (collections, credit notes, daily point, closings); TREASURY = owner, cashier, accountant (transactions, transfers, payments of interventions); TREASURY_CONTROL = owner (accounts, reversals, reopening, driver-account adjustments). Every member reads | Owner's choice, 08/12/2026; fixed rights in every plan (decision 06/12/2026) | Read-only notice per area on the web |
| 12 | Alerts: unpaid intervention (above); daily points not validated over the last 7 days (warning, cash desk); periods ended and not closed, per account (warning). No "out of service" action for them | Desktop AlertService | Routes `maintenance-events`, `cash`, `cash-closings` |
| 13 | Every figure is computed by the server: balances, consolidated cash, totals of a period, daily point totals, calendar indicators, driver debts. The browser only shows them (the difference previewed before a closing is the only subtraction it does) | Same money rules everywhere (§3, §17) | `TransactionsView`, `CollectionsView`, `DriverAccountsView` carry their totals |
| 14 | Settings › Regional freezes the currency as soon as an amount is recorded anywhere: drivers (salary, daily target, deposit), assignments (expected amount), interventions, treasury (opening balances, ledger) | Amounts are stored in minor units of the currency; the drivers and maintenance step had not added its check | `RecordedAmounts` |

## Not ported yet
Opening entries (debts, advances, shortages, repairs existing before FMS) and driver deposits (with payroll); salary
advances and their repayments (payroll); loans; the dashboard and reports (net result versus provisions).

## Tests
Server: `BalanceGuardTest` (lowest end-of-day balance), `ClosingScheduleTest` (periods, delay), `DailyPointPlannerTest`
(who is pointed, expected, exemption proposed), `CalendarDaysTest`, `DisplayFormatsTest`, `AlertServiceTest` (unpaid
intervention blocks the cash desk, 24-hour limit), `ModuleAreaTest`, `RequestBodiesTest`; database safety nets on
PostgreSQL 16; native queries of the repositories run on PostgreSQL. Web: `i18n/keys.test.ts` covers the new keys and
enums.

