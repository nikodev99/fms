# ADR SaaS-007 — Payroll, salary advances, loans, dashboard

Date: 08/12/2026 · Status: accepted · Code: `fms-server` 0.3.0-SNAPSHOT (Flyway V9), `apps/web` 0.3.0

## Context
The owner asked for payroll, loans and a dashboard "much richer than the desktop's", higher-plan figures to be added
to it later. The desktop (ADR desktop-003 #14-#15, desktop-004 §3 and §5, desktop-005 #9-#10) and the shared domain
(`PayrollCalculator`, `Payslip`, `Recoveries`, `RecoveryPolicy`, `LoanSchedule`, `LoanRules`, `OperatingResult`)
already define every rule: the SaaS ports them (§3). Taken without asking again, because the request was explicit:
no new chart library (charts drawn in SVG with the existing stack), payments recorded by hand only (Mobile Money
payouts need provider APIs and GU Pay, and are Standard), no PDF payslip yet (Standard, no PDF engine in the SaaS).

## Decisions

| # | Decision | Reason | Consequence |
|---|---|---|---|
| 1 | Payslip cycle of the desktop: DRAFT (recomputed at will: collections of the month, contributions and ITS scale in force on the 1st, driver account) → VALIDATED (amounts fixed, recoveries posted to the driver account) → PAID (outflow "Net salaries paid" of the chosen account, payment made outside the application) ; CANCELLED from a draft or a validated payslip not paid (recoveries given back) | Desktop ADR-003 #14-#15; instructions §4.7, §5 (calculation and payout are separate records) | `PayrollService`; `PayrollCalculator` unchanged |
| 2 | Validation first recomputes the draft; if an amount changed, the updated draft is **kept** (`noRollbackFor`) and the validation refused (`payroll.changedReview`) so that it is reviewed | Desktop behaviour: never validate figures the owner has not seen | One refusal, the web reloads the payslip |
| 3 | Recoveries proposed (advances first within the net, then shortages and other debts within the cap of Settings › Payroll); the user can only lower them, with a note | Code du travail art. 100-101 (desktop `RecoveryPolicy`) | `PayrollCalculator.validateRequested` |
| 4 | Payroll handled from the first full month after the start date; a month before it is refused with the category to use ("Salaires des mois antérieurs au démarrage") | Desktop ADR-005 #10 | `OperationsSettings.firstPayrollMonth` |
| 5 | Rights: `PAYROLL` = owner, accountant prepare and adjust drafts and are the **only readers** of the payslips (personal data, unlike the other modules that every member reads); `PAYROLL_CONTROL` = owner validates, pays, reverses, cancels | Desktop: validation, payment, cancellation are owner-only; salaries are not for the cashier or the fleet manager | The cashier sees only the "Advances" tab |
| 6 | Salary advances: outflow "Salary advances" (nature driver account, outside the result) + debt on the driver account; cash repayment never above the advance due. Reversed from Transactions (owner): the driver-account movement is reversed too | Desktop `AdvanceService` | Rights `TREASURY` (the cash desk pays them) |
| 7 | Reversal of module entries from the Transactions screen through a `ReversalHandler` per source: PAYROLL (payslip back to validated), ADVANCE (driver account), LOAN (the whole instalment) | Desktop `ReversalService` handlers; no dependency of the modules on the Transactions screen | `TransactionService` injects the handlers |
| 8 | Loans: constant annuity, proportional rate, interest rounded to the franc, last instalment settles the principal; bank instalment prevails with an implied rate; disbursement inflow posted once (optional account); instalments paid in order (principal = financing, interest and insurance = financial charges), latest reversed first; terms frozen once an instalment is paid or settled; cancellation only without payment, disbursement reversed | Desktop ADR-004 §3; instructions §7 | `LoanService`, `LoanRules` / `LoanSchedule` unchanged |
| 9 | Loan already running at the start date: no disbursement account (the funds are in the opening balances); instalments due before the start can be taken over "settled before the start" (owner), without any transaction; undone while no later instalment is paid in FMS | Desktop ADR-005 #9 | Freezes the start date |
| 10 | Rights for loans: `LOANS` = owner, accountant record and correct a loan; paying an instalment is `TREASURY`; cancelling, reversing and the opening entries are `TREASURY_CONTROL` | Same split as the treasury | |
| 11 | Flyway V9 repeats the rules in PostgreSQL: no delete of payslips and loans; payslip amounts consistent (net = net before recoveries − recoveries, cost = gross + charges, reason for an adjustment), one active payslip per driver and month, amounts fixed after validation, lines only while draft; a salary payment is the net of a validated payslip of the same driver; an instalment payment belongs to an instalment still due and never exceeds it; a disbursement is the principal of an active loan; schedule fixed once paid; a paid or settled instalment only goes back to due | Instructions §15 | 28 refusals checked (`v9-safety-nets.sql`) |
| 12 | The start date is frozen once a payslip or a settled instalment exists; a payslip's month counts as a recorded operation; payslips and loans freeze the currency | Desktop `startLocked`; amounts in minor units | `TreasuryHistory` |
| 13 | Alerts: instalment past due and unpaid = critical (blocks the members who can pay it); due within the delay of Settings › Fleet = warning | Desktop ADR-004 §7 | `TreasuryAlerts.instalmentSeverity` |
| 14 | Dashboard organised around the owner's questions (§23): what the fleet generated (operating revenue, collections and recovery), what it cost (operating expenses + employer cost of the validated payslips), operating result and margin (financial charges shown apart), net cash flow by nature (operating, payroll, driver accounts, financing, financial charges, investment; transfers neutral), consolidated cash at the start and the end of the period and per account, obligations today (driver debts, loans: outstanding, overdue, due soon, next instalment; unpaid interventions; salaries to pay), fleet, operating contribution per vehicle, recovery and debt per driver, twelve months of charts, latest entries. A month or since the start date | Desktop ADR-004 §5 enriched; definitions of §18 kept apart (result ≠ cash flow ≠ balances) | `DashboardService` + `DashboardFigures` (pure, tested) |
| 15 | Per-vehicle contribution counts only the operating entries recorded on the vehicle; salaries and entries without a vehicle are not shared out (row "without vehicle") | Sharing rules would be invented business logic | Explained under the table |
| 16 | Charts drawn in SVG (`MonthBars`): one axis, recessive grid, legend, tooltip, table view; colours of the validated reference palette, stepped for dark mode | No new dependency without the owner's agreement | A chart library can replace it later |

## Not done yet
Provisions versus result (Q3 of §23: the bases of `AllocationRule` are defined, the calculation of the amounts to
reserve is not specified), opening entries of debts and advances existing before FMS, driver deposits, PDF payslips
and reports, Mobile Money payouts, higher-plan figures of the dashboard (Standard and Premium analyses).

## Tests
Server: `DashboardFiguresTest` (cash flow by nature, reversals, breakdown, contribution per vehicle, margin),
`PayrollTotalsTest`, `LoanOutstandingTest`, `InstalmentAlertTest`, `ModuleAreaTest`, `RequestBodiesTest`; the domain
tests of `PayrollCalculator` and `LoanSchedule` (Excel and bank vectors). Database: `v9-safety-nets.sql` and
`v8-safety-nets.sql` re-run on PostgreSQL 16. Web: `i18n/keys.test.ts` covers the new keys and enums.

