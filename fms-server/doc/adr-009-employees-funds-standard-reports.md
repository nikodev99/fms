# ADR SaaS-009 — Employees (Basic), funds / GL, advanced loans and the Standard reports

Date: 10/12/2026 · Status: accepted · Code: `fms-server` 0.3.0-SNAPSHOT (Flyway V11), `fms-domain`, `apps/web` 0.3.0

## Context
The owner asked for: in **Basic**, the payroll of members who are not drivers (an accountant, a cashier, the owner
himself), monthly salary with the same taxes; in **Standard**, a complete management of the provisions — one GL per
provision, where the money goes and from which an outflow is paid, so that "for this provision I have so much today";
the salaries and what is left to the owner having their account too; loans with their GL (a loan taken for a vehicle
is repaid by that GL, or optionally by the owner's); the true profit of each vehicle; drivers compared over a period
with projection and regularity (the collection calendar stays Basic); this month against the same month last year; a
simple cash forecast ("will I have enough money next month?"). The advanced forecast is Premium and not coded.

Asked and answered (10/12/2026): GL = **envelopes on the real cash** (not money moved between accounts); share-out
**at the validation of the daily point**; an outflow larger than its GL is **accepted, the GL goes negative and an
alert says so**; employees = **an employee record, with an optional link to a member** (the owner included).

## Decisions

| # | Decision | Reason | Consequence |
|---|---|---|---|
| 1 | `Employee` (domain) = a payee other than a driver: job, hire and end dates, fixed monthly salary, CNSS / ITS subject, family situation, optional `userId` (one record per member, the owner included). Shared interface `Payee` (driver and employee); `PayrollCalculator` unchanged in substance | Same contributions, same ITS, same prorata of the first month (ADR-008 #9) for everybody paid | `EmployeePayrollTest`: an employee and a driver on the same fixed salary get the same payslip |
| 2 | Employees are **Basic**; read and written by the payroll roles (owner, accountant); their payslips are prepared with the drivers' (one per employee employed in the month), no commission, no recovery (no driver account), no DELETE (end date + INACTIVE) | Paying one's staff is essential, not an upgrade | `payslip.driver_id` nullable + `employee_id`, exactly one of the two (`payslip_payee`), an employee only FIXED; unique per month |
| 3 | The profile shows "Salarié de l’organisation"; the owner and the accountant open or create their own record from it ("Je suis aussi salarié"); the team list marks salaried members | Owner's request: "the owner can say in his profile that he is also an employee" | `ProfileView.salaried`; `/api/employees/members` (the team list is the owner's only, the accountant also keeps employees) |
| 4 | **Funds (GL) = envelopes on the consolidated cash**: the money stays in the real accounts; a fund only says what it is for. Kinds: PROVISION (one per allocation rule, except "owner's income"), PAYROLL (one), LOAN (one per loan, with `advanced_loans`). The owner's fund is not a row: **consolidated cash − Σ funds** | No fictitious movement between accounts, the treasury stays the truth; the invariant Σ funds + owner = consolidated holds by construction | `fund`, `fund_entry` (frozen), `fund_allocation` (frozen) |
| 5 | **Share-out at the validation of the daily point** (`FundAllocator`): payroll fund = commission on the drivers' validated collections + the day's share of the fixed salaries (drivers and employees); loan funds = the day's share of the month's instalment; provisions by their basis: % of collections, % after the payroll share, fixed monthly, fixed monthly × vehicles in service; per km when a higher mileage is recorded on a vehicle. A monthly amount is shared by calendar day with cumulative rounding (a month fully validated gives exactly the amount); fixed shares are given once a day, at the first validation of that day | Owner's choice; the daily point is the moment the collections are known and checked | A day whose point is never validated gives no share (a transfer catches up); employer charges are not in the payroll fund: they go through a provision rule "Payroll charges" |
| 6 | **Spending**: every ledger outflow goes to one fund, chosen in this order: the fund picked at entry (owner / accountant), else salaries and advances → the payroll fund, an instalment → its loan's fund, else the category's fund (owner's mapping), else the owner. A reversal gives the money back to the fund that paid | One rule for all modules; the cashier records, the category decides | `LedgerListener` on `Ledger.post` / `reverse`, `FundChoice` (fund chosen for one posting); `fund.choice.role` if a cashier picks one |
| 7 | An outflow is **never refused** for lack of money in its fund; the fund goes negative and a WARNING alert "Enveloppe … à découvert" points to the funds page; the owner refills by a **transfer** between funds (owner's fund included), never above what the source holds | Owner's choice: the repair must be paid; the alert tells him which reserve was too small | `AlertService` (kind FUND); transfers: TRANSFER entries, `fund.transfer.insufficient` |
| 8 | **Advanced loans**: a loan's fund pays only its own instalments; an instalment is paid by that fund or, on request, by the owner's (`fromOwner`), nothing else; statement of the loan: principal / interest / insurance paid and remaining, next due, the fund's balance and its cover of the next instalment | Owner's request ("only the GL of this vehicle repays this loan, optionally the owner's") | `fund.loanOnlyForItsInstalments`, `fund.instalmentFromLoanOrOwner`; `/api/reports/loans/{id}` |
| 9 | **True profit per vehicle**: revenue (operating inflows on the vehicle) − operating costs − repairs (paid interventions) − salaries (employer cost of each driver's validated payslips, split between the vehicles by his collections, largest remainder) − financial charges (interest, insurance); principal repaid is not a cost but lowers the cash the vehicle left; margin; payback = profit since the start ÷ purchase price | Instructions §4.1 (replacement assessment), §13; same definitions as the operating result (§18) | `VehicleProfitability`; transactions not attached to a vehicle stay out of this report |
| 10 | **Drivers compared** over any period ≤ 366 days (may end in the future): rate = received ÷ expected; **regularity** = full days ÷ (full + partial + missed), exempt and rest days excluded; projection = received + expected of the remaining days × current rate; rank by rate, then regularity, then received. Built on the collection calendar's cells: the calendar itself stays Basic | Owner's question ("nothing to do with the calendar, which stays Basic"): same data, a different reading | `DriverComparison` |
| 11 | **Period comparison**: the month against the same month last year, the year to date against the same months last year (revenue, charges, result, collections), the 24-month series and the operating categories; changes in basis points of the previous figure (null when it was zero) | Owner's request | `/api/reports/comparison`; same aggregate as the dashboard (ADR-008 #13) |
| 12 | **Simple cash forecast**: today's consolidated cash → end of this month → end of next month; in: planned collections of the calendar × recovery rate of the last 90 validated days (capped at 100 %, 100 % without history); out: validated unpaid payslips, then the net of the last month (or of this month once validated), due instalments of active loans, usual expenses (operating outflows, average of the last 3 full months, prorated for the rest of this month). Verdict ENOUGH / TIGHT (closing < 10 % of next month's outflows) / SHORT (negative at either end). Nothing is invented: every line comes from recorded data | "Will I have enough money next month?"; the multi-month forecast with scenarios is Premium (not coded) | `CashForecast` |
| 13 | Features (Standard and Premium): `fund_accounting`, `advanced_loans`, `vehicle_profitability`, `driver_comparison`, `period_comparison`, `cash_forecast`; checked by the server on each endpoint; the web reads them from `/api/settings/access` and shows locked tabs with the plan that unlocks them | Instructions §12: one entitlement mechanism, enforced server-side | gu-subscription stays generic. **Existing databases**: the catalogue is loaded with INSERT_MISSING, so plans already in the database do not get the new features from `application.yml` — set them once (dev: OVERWRITE, or the plan administration) |
| 14 | Funds and reports are read by the owner and the accountant (`ModuleArea.FUNDS`); transfers and category links by the owner (`TREASURY_CONTROL`) | Personal and strategic figures | Sidebar: "Enveloppes (GL)" in Finances, "Rapports" in Analyse, for these two roles |
| 15 | Flyway V11: employee (no delete, one per member), payslip payee check and frozen rule made null-safe, fund (kind ⇔ link, one payroll fund, one per rule and per loan, nature fixed, no delete), fund_allocation (KM ⇔ vehicle and km, fixed shares once a day, frozen), fund_entry (shape per kind, one spending per transaction, given back once, frozen), category → fund FK | Instructions §15 | `v11-safety-nets.sql`: 31 refusals |

## Basic → Standard → Basic
* **Basic**: employees and their payslips, the payroll, provisions as rules (what should be set aside, ADR-003). No
  fund is created or fed; outflows are not followed by fund; the reports tabs and the funds page show what they do,
  locked, with the plan that unlocks them.
* **Upgrade to Standard**: at their first use (funds page, first validated daily point, first outflow) the payroll fund, one fund per provision rule and one per
  running loan are created **at zero**; history is not shared out after the fact (it would invent reserves that were
  never kept). From the next validated daily point the funds fill and the outflows draw on them. To start with the
  reserves he actually has, the owner transfers from his fund (e.g. "Dotation initiale"). Reports read the past:
  they are complete at once (vehicle profit, comparison with last year, forecast).
* **Downgrade**: nothing more is shared out or followed; balances and movements stay readable as history (the funds
  page says so); nothing is deleted. Back to Standard: the funds resume from their balance.

## Not done yet
Funds and employees on the desktop and in Excel (SaaS only; the shared rules are in `fms-domain`); Excel first-month
prorata (ADR-008 #9); a catch-up of the fixed shares of days never validated; the Premium forecast; PDF of the reports.

## Tests
Domain: `EmployeePayrollTest`, `FundAllocatorTest` (shares of a day, later batch of the same day, a full month gives
exactly the monthly amounts, per km, credit notes), `StandardReportsTest` (vehicle profit and salary split, regularity
and projection, forecast verdicts). Server: `AlertServiceTest` (negative fund warns, never blocks), `ReportInputsTest`,
`PayrollTotalsTest`, `RequestBodiesTest`. Database: V11 on PostgreSQL 16, `v11-safety-nets.sql`, report queries run.
Web: keys and enums (`keys.test.ts`), screens against a mock on Basic and Standard, 1440 px and 390 px.

