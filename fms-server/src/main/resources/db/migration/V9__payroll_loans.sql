-- FMS SaaS — payroll (payslips and their contribution lines) and loans (schedule, disbursement, instalments)
-- (ADR SaaS-007). Same tables and safety nets as the desktop migrations V007 (payslip) and V008 (loan), with
-- organisation_id on every row and composite foreign keys (organisation_id, id). Amounts in minor units of the
-- organisation currency, rates in basis points. Salary advances need no table: an outflow of the ledger and a movement
-- of the driver account (source ADVANCE), both created by V8.
-- Never edit this file once delivered: add a new migration.

-- ---------------------------------------------------------------- payslips (instructions §4.7)
-- DRAFT (recomputed at will) → VALIDATED (amounts fixed, recoveries posted to the driver account) → PAID (outflow
-- "Net salaries paid" linked). CANCELLED from a draft or a validated payslip not paid, with a reason.
create table payslip (
                         id                      bigint generated always as identity primary key,
                         organisation_id         bigint        not null references organization (id),
                         version                 bigint        not null default 0,
                         period                  date          not null,
                         driver_id               bigint        not null,
                         pay_scheme              varchar(25)   not null,
                         collections_base        bigint        not null,
                         fixed_part              bigint        not null,
                         commission              bigint        not null,
                         adjustment              bigint        not null,
                         adjustment_reason       varchar(300),
                         gross                   bigint        not null,
                         employee_contributions  bigint        not null,
                         its                     bigint        not null,
                         its_parts_tenths        integer       not null,
                         net_before_recoveries   bigint        not null,
                         advance_recovered       bigint        not null,
                         shortage_recovered      bigint        not null,
                         other_debt_recovered    bigint        not null,
                         recovery_note           varchar(300),
                         net_payable             bigint        not null,
                         employer_charges        bigint        not null,
                         employer_cost           bigint        not null,
                         status                  varchar(10)   not null,
                         validated_by            varchar(100),
                         validated_at            timestamptz,
                         paid_date               date,
                         account_id              bigint,
                         payment_reference       varchar(60),
                         transaction_id          bigint,
                         cancel_reason           varchar(300),
                         created_at              timestamptz   not null,
                         updated_at              timestamptz   not null,
                         constraint payslip_org_id_uq unique (organisation_id, id),
                         constraint payslip_driver_fk foreign key (organisation_id, driver_id) references driver (organisation_id, id),
                         constraint payslip_account_fk foreign key (organisation_id, account_id)
                             references financial_account (organisation_id, id),
                         constraint payslip_transaction_fk foreign key (organisation_id, transaction_id)
                             references financial_transaction (organisation_id, id),
                         constraint payslip_period check (extract(day from period) = 1),
                         constraint payslip_scheme check (pay_scheme in ('FIXED', 'PERCENTAGE', 'FIXED_PLUS_COMMISSION')),
                         constraint payslip_amounts check (fixed_part >= 0 and commission >= 0 and gross >= 0
                             and employee_contributions >= 0 and its >= 0 and its_parts_tenths > 0 and net_before_recoveries >= 0
                             and advance_recovered >= 0 and shortage_recovered >= 0 and other_debt_recovered >= 0 and net_payable >= 0
                             and employer_charges >= 0),
                         constraint payslip_net check (net_payable = net_before_recoveries - advance_recovered - shortage_recovered
                             - other_debt_recovered),
                         constraint payslip_cost check (employer_cost = gross + employer_charges),
                         constraint payslip_adjustment check (adjustment = 0 or adjustment_reason is not null),
                         constraint payslip_status check (status in ('DRAFT', 'VALIDATED', 'PAID', 'CANCELLED')),
                         constraint payslip_validated check (status in ('DRAFT', 'CANCELLED') or validated_at is not null),
                         constraint payslip_paid check ((status = 'PAID' and paid_date is not null
                             and (transaction_id is not null or net_payable = 0))
                             or (status <> 'PAID' and transaction_id is null and paid_date is null)),
                         constraint payslip_cancelled check ((status = 'CANCELLED') = (cancel_reason is not null))
);

-- One payslip per driver and month, a cancelled one excepted.
create unique index payslip_period_driver_uq on payslip (organisation_id, period, driver_id)
    where status <> 'CANCELLED';
create index payslip_org_period_idx on payslip (organisation_id, period);

create trigger payslip_no_delete
    before delete on payslip
    for each row execute function fms_forbid_change();

-- A draft is recomputed at will. After validation the amounts are fixed: only the status and the payment move
-- (VALIDATED → PAID → VALIDATED when the payment is reversed, VALIDATED → CANCELLED); a cancelled payslip is final.
create function fms_payslip_frozen() returns trigger
    language plpgsql as
$$
begin
    if new.organisation_id <> old.organisation_id or new.period <> old.period or new.driver_id <> old.driver_id then
        raise exception 'FMS: a payslip keeps its driver and its month' using errcode = 'P0001';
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

create trigger payslip_frozen
    before update on payslip
    for each row execute function fms_payslip_frozen();

-- Contribution lines: code, name, base, rate and amount copied, so that the payslip stays the proof of its
-- calculation when the settings change. Rewritten while the payslip is a draft, fixed afterwards.
create table payslip_line (
                              id                 bigint generated always as identity primary key,
                              organisation_id    bigint        not null references organization (id),
                              payslip_id         bigint        not null,
                              position           integer       not null,
                              code               varchar(40)   not null,
                              name               varchar(120)  not null,
                              contribution_group varchar(15)   not null,
                              payer              varchar(10)   not null,
                              base               bigint        not null,
                              rate_bp            integer       not null,
                              amount             bigint        not null,
                              constraint payslip_line_payslip_fk foreign key (organisation_id, payslip_id) references payslip (organisation_id, id),
                              constraint payslip_line_position_uq unique (payslip_id, position),
                              constraint payslip_line_group check (contribution_group in ('CNSS', 'CAMU', 'PAYROLL_TAX', 'OTHER')),
                              constraint payslip_line_payer check (payer in ('EMPLOYEE', 'EMPLOYER')),
                              constraint payslip_line_amounts check (base >= 0 and amount >= 0 and rate_bp between 0 and 10000)
);

create function fms_payslip_line_draft_only() returns trigger
    language plpgsql as
$$
begin
    if tg_op = 'UPDATE' then
        raise exception 'FMS: the lines of a payslip do not change: recompute the draft' using errcode = 'P0001';
    end if;
    if (select status from payslip where id = coalesce(new.payslip_id, old.payslip_id)) <> 'DRAFT' then
        raise exception 'FMS: the lines of a validated payslip are fixed' using errcode = 'P0001';
    end if;
    return coalesce(new, old);
end;
$$;

create trigger payslip_line_draft_only
    before insert or update or delete on payslip_line
    for each row execute function fms_payslip_line_draft_only();

-- ---------------------------------------------------------------- loans (instructions §7)
create table loan (
                      id                          bigint generated always as identity primary key,
                      organisation_id             bigint        not null references organization (id),
                      version                     bigint        not null default 0,
                      lender                      varchar(80)   not null,
                      reference                   varchar(60),
                      purpose                     varchar(200),
                      principal                   bigint        not null,
                      annual_rate_bp              integer       not null,
                      term_count                  integer       not null,
                      frequency                   varchar(12)   not null,
                      first_due_date              date          not null,
                      insurance_per_instalment    bigint        not null default 0,
                      bank_instalment             bigint,
                      disbursement_date           date,
                      disbursement_account_id     bigint,
                      disbursement_transaction_id bigint,
                      status                      varchar(10)   not null,
                      cancel_reason               varchar(300),
                      notes                       varchar(1000),
                      created_at                  timestamptz   not null,
                      updated_at                  timestamptz   not null,
                      constraint loan_org_id_uq unique (organisation_id, id),
                      constraint loan_account_fk foreign key (organisation_id, disbursement_account_id)
                          references financial_account (organisation_id, id),
                      constraint loan_transaction_fk foreign key (organisation_id, disbursement_transaction_id)
                          references financial_transaction (organisation_id, id),
                      constraint loan_principal check (principal > 0),
                      constraint loan_rate check (annual_rate_bp between 0 and 10000),
                      constraint loan_term check (term_count between 1 and 600),
                      constraint loan_frequency check (frequency in ('MONTHLY', 'QUARTERLY', 'SEMIANNUAL', 'ANNUAL')),
                      constraint loan_insurance check (insurance_per_instalment >= 0),
                      constraint loan_bank_instalment check (bank_instalment is null or bank_instalment > 0),
                      constraint loan_disbursement check ((disbursement_account_id is null) = (disbursement_date is null)),
                      constraint loan_disbursement_tx check (disbursement_transaction_id is null or disbursement_account_id is not null),
                      constraint loan_status check (status in ('ACTIVE', 'REPAID', 'CANCELLED')),
                      constraint loan_cancelled check ((status = 'CANCELLED') = (cancel_reason is not null))
);

create trigger loan_no_delete
    before delete on loan
    for each row execute function fms_forbid_change();

-- Disbursement posted once; a cancelled loan is final.
create function fms_loan_checks() returns trigger
    language plpgsql as
$$
begin
    if old.status = 'CANCELLED' then
        raise exception 'FMS: a cancelled loan cannot change' using errcode = 'P0001';
    end if;
    if old.disbursement_transaction_id is not null
        and (new.disbursement_transaction_id is distinct from old.disbursement_transaction_id
            or new.disbursement_account_id is distinct from old.disbursement_account_id
            or new.disbursement_date is distinct from old.disbursement_date) then
        raise exception 'FMS: the disbursement of a loan is posted: it cannot change' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger loan_checks
    before update on loan
    for each row execute function fms_loan_checks();

-- Financed vehicles: optional (one, several or none).
create table loan_vehicle (
                              organisation_id bigint not null references organization (id),
                              loan_id         bigint not null,
                              vehicle_id      bigint not null,
                              primary key (loan_id, vehicle_id),
                              constraint loan_vehicle_loan_fk foreign key (organisation_id, loan_id) references loan (organisation_id, id),
                              constraint loan_vehicle_vehicle_fk foreign key (organisation_id, vehicle_id) references vehicle (organisation_id, id)
);

-- SETTLED_BEFORE_START: instalment of a loan already running at the start date, paid before it (opening entry):
-- its principal is repaid, no transaction exists in FMS.
create table loan_instalment (
                                 id              bigint generated always as identity primary key,
                                 organisation_id bigint        not null references organization (id),
                                 version         bigint        not null default 0,
                                 loan_id         bigint        not null,
                                 seq             integer       not null,
                                 due_date        date          not null,
                                 principal       bigint        not null,
                                 interest        bigint        not null,
                                 insurance       bigint        not null,
                                 total           bigint        not null,
                                 balance_after   bigint        not null,
                                 status          varchar(25)   not null,
                                 paid_on         date,
                                 account_id      bigint,
                                 principal_tx_id bigint,
                                 interest_tx_id  bigint,
                                 insurance_tx_id bigint,
                                 created_at      timestamptz   not null,
                                 updated_at      timestamptz   not null,
                                 constraint loan_instalment_org_id_uq unique (organisation_id, id),
                                 constraint loan_instalment_seq_uq unique (loan_id, seq),
                                 constraint loan_instalment_loan_fk foreign key (organisation_id, loan_id) references loan (organisation_id, id),
                                 constraint loan_instalment_account_fk foreign key (organisation_id, account_id)
                                     references financial_account (organisation_id, id),
                                 constraint loan_instalment_principal_tx_fk foreign key (organisation_id, principal_tx_id)
                                     references financial_transaction (organisation_id, id),
                                 constraint loan_instalment_interest_tx_fk foreign key (organisation_id, interest_tx_id)
                                     references financial_transaction (organisation_id, id),
                                 constraint loan_instalment_insurance_tx_fk foreign key (organisation_id, insurance_tx_id)
                                     references financial_transaction (organisation_id, id),
                                 constraint loan_instalment_seq check (seq >= 1),
                                 constraint loan_instalment_amounts check (principal >= 0 and interest >= 0 and insurance >= 0
                                     and balance_after >= 0),
                                 constraint loan_instalment_total check (total = principal + interest + insurance),
                                 constraint loan_instalment_status check (status in ('DUE', 'PAID', 'CANCELLED', 'SETTLED_BEFORE_START')),
                                 constraint loan_instalment_paid check ((status = 'PAID') = (paid_on is not null and account_id is not null)),
                                 constraint loan_instalment_links check (status = 'PAID'
                                     or (principal_tx_id is null and interest_tx_id is null and insurance_tx_id is null))
);

create index loan_instalment_due_idx on loan_instalment (organisation_id, status, due_date);

-- A paid instalment only goes back to DUE (its payment reversed); a settled one only goes back to DUE (opening entry
-- undone); a cancelled one is final. Only an instalment still due is deleted (schedule rebuilt before any payment).
create function fms_loan_instalment_checks() returns trigger
    language plpgsql as
$$
begin
    if tg_op = 'DELETE' then
        if old.status <> 'DUE' then
            raise exception 'FMS: only an instalment still due can be removed' using errcode = 'P0001';
        end if;
        if exists (select 1 from loan_instalment i where i.loan_id = old.loan_id
                                                     and i.status in ('PAID', 'SETTLED_BEFORE_START')) then
            raise exception 'FMS: the schedule of a loan is fixed once an instalment is paid' using errcode = 'P0001';
        end if;
        return old;
    end if;
    if new.organisation_id <> old.organisation_id or new.loan_id <> old.loan_id or new.seq <> old.seq
        or new.due_date <> old.due_date or new.principal <> old.principal or new.interest <> old.interest
        or new.insurance <> old.insurance or new.balance_after <> old.balance_after then
        raise exception 'FMS: an instalment keeps its amounts: rebuild the schedule' using errcode = 'P0001';
    end if;
    if old.status = 'CANCELLED'
        or (old.status in ('PAID', 'SETTLED_BEFORE_START') and new.status <> 'DUE') then
        raise exception 'FMS: a paid instalment cannot change: reverse its payment' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger loan_instalment_checks
    before update or delete on loan_instalment
    for each row execute function fms_loan_instalment_checks();

-- ---------------------------------------------------------------- ledger entries of payroll and loans
-- A salary payment (source PAYROLL) belongs to a validated payslip of the same driver and is its net payable.
-- An instalment payment (source LOAN) belongs to an instalment still due and never exceeds it.
-- A disbursement (source LOAN_DISBURSEMENT) belongs to an active loan and is its principal.
create function fms_payroll_loan_entry_checks() returns trigger
    language plpgsql as
$$
declare
    v_payslip     payslip%rowtype;
    v_instalment  loan_instalment%rowtype;
    v_loan        loan%rowtype;
begin
    if new.reversal_of_id is not null then
        return new;
    end if;
    if new.source = 'PAYROLL' then
        select * into v_payslip from payslip p where p.id = new.source_id and p.organisation_id = new.organisation_id;
        if not found or v_payslip.status <> 'VALIDATED' then
            raise exception 'FMS: a salary payment belongs to a validated payslip' using errcode = 'P0001';
        end if;
        if new.amount <> v_payslip.net_payable or new.driver_id is distinct from v_payslip.driver_id then
            raise exception 'FMS: a salary payment is the net payable of its payslip' using errcode = 'P0001';
        end if;
    elsif new.source = 'LOAN' then
        select * into v_instalment from loan_instalment i
        where i.id = new.source_id and i.organisation_id = new.organisation_id;
        if not found or v_instalment.status <> 'DUE' then
            raise exception 'FMS: an instalment payment belongs to an instalment still due' using errcode = 'P0001';
        end if;
        if new.amount > v_instalment.total then
            raise exception 'FMS: an instalment payment never exceeds the instalment' using errcode = 'P0001';
        end if;
    elsif new.source = 'LOAN_DISBURSEMENT' then
        select * into v_loan from loan l where l.id = new.source_id and l.organisation_id = new.organisation_id;
        if not found or v_loan.status <> 'ACTIVE' or new.amount <> v_loan.principal then
            raise exception 'FMS: a disbursement is the principal of an active loan' using errcode = 'P0001';
        end if;
    end if;
    return new;
end;
$$;

create trigger financial_transaction_payroll_loan
    before insert on financial_transaction
    for each row execute function fms_payroll_loan_entry_checks();
