-- FMS SaaS — employees (salaried members and staff other than drivers, the owner included) and funds ("GL":
-- envelopes earmarked on the real cash, ADR SaaS-009). Amounts in minor units of the organisation currency.
-- Never edit this file once delivered: add a new migration.

-- ---------------------------------------------------------------- employees (Basic)
-- Paid a fixed monthly salary with the same contributions and ITS as a driver; no commission, no driver account. A
-- member of the organisation (the owner included) may be linked to his record; staff without access have none.
create table employee (
                          id                  bigint generated always as identity primary key,
                          organisation_id     bigint        not null references organization (id),
                          version             bigint        not null default 0,
                          last_name           varchar(60)   not null,
                          first_name          varchar(60),
                          job_title           varchar(60)   not null,
                          phone               varchar(30),
                          user_id             bigint        references app_user (id),
                          hire_date           date          not null,
                          end_date            date,
                          status              varchar(10)   not null,
                          monthly_salary      bigint        not null,
                          cnss_subject        boolean       not null,
                          cnss_number         varchar(30),
                          its_subject         boolean       not null,
                          marital_status      varchar(10),
                          dependent_children  integer,
                          notes               varchar(1000),
                          created_at          timestamptz   not null,
                          updated_at          timestamptz   not null,
                          constraint employee_org_id_uq unique (organisation_id, id),
                          constraint employee_status check (status in ('ACTIVE', 'INACTIVE')),
                          constraint employee_salary check (monthly_salary > 0),
                          constraint employee_dates check (end_date is null or end_date >= hire_date),
                          constraint employee_marital_status check (marital_status is null
                              or marital_status in ('SINGLE', 'MARRIED', 'DIVORCED', 'WIDOWED')),
                          constraint employee_children check (dependent_children is null or dependent_children between 0 and 20),
                          constraint employee_cnss_number check (cnss_subject or cnss_number is null)
);

-- One record per member and organisation.
create unique index employee_user_uq on employee (organisation_id, user_id) where user_id is not null;

create trigger employee_no_delete
    before delete on employee
    for each row execute function fms_forbid_change();

-- A payslip belongs to a driver or to an employee, never both.
alter table payslip alter column driver_id drop not null;
alter table payslip add column employee_id bigint;
alter table payslip add constraint payslip_employee_fk foreign key (organisation_id, employee_id)
    references employee (organisation_id, id);
alter table payslip add constraint payslip_payee check ((driver_id is null) <> (employee_id is null));
alter table payslip add constraint payslip_employee_scheme check (employee_id is null
    or (pay_scheme = 'FIXED' and commission = 0 and collections_base = 0 and advance_recovered = 0
        and shortage_recovered = 0 and other_debt_recovered = 0));
create unique index payslip_period_employee_uq on payslip (organisation_id, period, employee_id)
    where status <> 'CANCELLED' and employee_id is not null;

-- Same rules as V9, the payee being a driver or an employee (null-safe comparisons).
create or replace function fms_payslip_frozen() returns trigger
    language plpgsql as
$$
begin
    if new.organisation_id <> old.organisation_id or new.period <> old.period
        or new.driver_id is distinct from old.driver_id or new.employee_id is distinct from old.employee_id then
        raise exception 'FMS: a payslip keeps its payee and its month' using errcode = 'P0001';
    end if;
    if old.status = 'CANCELLED' then
        raise exception 'FMS: a cancelled payslip cannot change' using errcode = 'P0001';
    end if;
    if old.status <> 'DRAFT' and (new.status = 'DRAFT' or new.gross <> old.gross or new.net_payable <> old.net_payable
        or new.employer_cost <> old.employer_cost or new.advance_recovered <> old.advance_recovered
        or new.shortage_recovered <> old.shortage_recovered
        or new.other_debt_recovered <> old.other_debt_recovered or new.its <> old.its
        or new.employee_contributions <> old.employee_contributions
        or new.collections_base <> old.collections_base or new.adjustment <> old.adjustment) then
        raise exception 'FMS: a validated payslip keeps its amounts' using errcode = 'P0001';
    end if;
    if old.status = 'PAID' and new.status = 'CANCELLED' then
        raise exception 'FMS: a paid payslip is cancelled after its payment is reversed' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

-- ---------------------------------------------------------------- funds (Standard)
-- The money stays in the real accounts; every franc of the consolidated cash belongs to one fund. The owner's fund
-- is not a row: it is the consolidated cash minus the other funds (what he can withdraw).
create table fund (
                      id                  bigint generated always as identity primary key,
                      organisation_id     bigint        not null references organization (id),
                      version             bigint        not null default 0,
                      kind                varchar(10)   not null,
                      name                varchar(80)   not null,
                      allocation_rule_id  bigint,
                      loan_id             bigint,
                      active              boolean       not null default true,
                      created_at          timestamptz   not null,
                      updated_at          timestamptz   not null,
                      constraint fund_org_id_uq unique (organisation_id, id),
                      constraint fund_kind check (kind in ('PROVISION', 'PAYROLL', 'LOAN')),
                      constraint fund_links check (((kind = 'PROVISION') = (allocation_rule_id is not null))
                          and ((kind = 'LOAN') = (loan_id is not null))),
                      constraint fund_rule_fk foreign key (organisation_id, allocation_rule_id)
                          references allocation_rule (organisation_id, id),
                      constraint fund_loan_fk foreign key (organisation_id, loan_id) references loan (organisation_id, id)
);

create unique index fund_payroll_uq on fund (organisation_id) where kind = 'PAYROLL';
create unique index fund_rule_uq on fund (organisation_id, allocation_rule_id) where allocation_rule_id is not null;
create unique index fund_loan_uq on fund (organisation_id, loan_id) where loan_id is not null;

create trigger fund_no_delete
    before delete on fund
    for each row execute function fms_forbid_change();

-- A fund keeps its nature and its link; only its name (kept in step with its rule or loan) and its state move.
create function fms_fund_identity() returns trigger
    language plpgsql as
$$
begin
    if new.organisation_id <> old.organisation_id or new.kind <> old.kind
        or new.allocation_rule_id is distinct from old.allocation_rule_id
        or new.loan_id is distinct from old.loan_id then
        raise exception 'FMS: a fund keeps its nature' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger fund_identity
    before update on fund
    for each row execute function fms_fund_identity();

-- A share-out: the collections of a validated batch of daily points (kind DAY; the first of a day carries the fixed
-- shares), or a higher mileage recorded (kind KM).
create table fund_allocation (
                                 id                  bigint generated always as identity primary key,
                                 organisation_id     bigint        not null references organization (id),
                                 allocation_date     date          not null,
                                 kind                varchar(4)    not null,
                                 first_of_day        boolean       not null,
                                 collections         bigint        not null,
                                 vehicle_id          bigint,
                                 km                  bigint,
                                 created_by          varchar(100)  not null,
                                 created_at          timestamptz   not null,
                                 constraint fund_allocation_org_id_uq unique (organisation_id, id),
                                 constraint fund_allocation_kind check (kind in ('DAY', 'KM')),
                                 constraint fund_allocation_km check ((kind = 'KM') = (vehicle_id is not null and km is not null and km > 0)),
                                 constraint fund_allocation_vehicle_fk foreign key (organisation_id, vehicle_id)
                                     references vehicle (organisation_id, id)
);

-- The fixed shares of a day are given once.
create unique index fund_allocation_first_uq on fund_allocation (organisation_id, allocation_date)
    where kind = 'DAY' and first_of_day;

create trigger fund_allocation_frozen
    before update or delete on fund_allocation
    for each row execute function fms_forbid_change();

-- Movements of a fund. ALLOCATION +, SPENDING − (an outflow of the ledger paid by this fund), REVERSAL + (its
-- reversal), TRANSFER ± (decided by the owner; peer null = the owner's fund).
create table fund_entry (
                            id                  bigint generated always as identity primary key,
                            organisation_id     bigint        not null references organization (id),
                            fund_id             bigint        not null,
                            entry_date          date          not null,
                            kind                varchar(12)   not null,
                            amount              bigint        not null,
                            allocation_id       bigint,
                            transaction_id      bigint,
                            reversal_of_id      bigint,
                            peer_fund_id        bigint,
                            basis               varchar(40),
                            label               varchar(200)  not null,
                            created_by          varchar(100)  not null,
                            created_at          timestamptz   not null,
                            constraint fund_entry_org_id_uq unique (organisation_id, id),
                            constraint fund_entry_fund_fk foreign key (organisation_id, fund_id) references fund (organisation_id, id),
                            constraint fund_entry_peer_fk foreign key (organisation_id, peer_fund_id) references fund (organisation_id, id),
                            constraint fund_entry_allocation_fk foreign key (organisation_id, allocation_id)
                                references fund_allocation (organisation_id, id),
                            constraint fund_entry_transaction_fk foreign key (organisation_id, transaction_id)
                                references financial_transaction (organisation_id, id),
                            constraint fund_entry_reversal_fk foreign key (organisation_id, reversal_of_id)
                                references fund_entry (organisation_id, id),
                            constraint fund_entry_kind check (kind in ('ALLOCATION', 'SPENDING', 'REVERSAL', 'TRANSFER')),
                            constraint fund_entry_shape check (
                                (kind = 'ALLOCATION' and amount > 0 and allocation_id is not null and transaction_id is null
                                    and peer_fund_id is null)
                                    or (kind = 'SPENDING' and amount < 0 and transaction_id is not null and allocation_id is null
                                    and peer_fund_id is null)
                                    or (kind = 'REVERSAL' and amount > 0 and transaction_id is not null and reversal_of_id is not null)
                                    or (kind = 'TRANSFER' and amount <> 0 and transaction_id is null and allocation_id is null
                                    and peer_fund_id is distinct from fund_id))
);

-- An outflow is paid by one fund at most, and given back once.
create unique index fund_entry_spending_uq on fund_entry (organisation_id, transaction_id) where kind = 'SPENDING';
create unique index fund_entry_reversal_uq on fund_entry (organisation_id, reversal_of_id) where kind = 'REVERSAL';
create index fund_entry_fund_idx on fund_entry (organisation_id, fund_id, entry_date);

create trigger fund_entry_frozen
    before update or delete on fund_entry
    for each row execute function fms_forbid_change();

-- A category of outflows may be paid by a fund of provision or of salaries (never by a loan: instalments only).
alter table transaction_category add column fund_id bigint;
alter table transaction_category add constraint transaction_category_fund_fk foreign key (organisation_id, fund_id)
    references fund (organisation_id, id);
