-- FMS SaaS — treasury accounts, the single cash ledger, internal transfers, cash closings by period, driver
-- collections and credit notes, daily points, driver accounts, payment of interventions (ADR SaaS-006).
-- Same tables and safety nets as the desktop migrations V007 and V009, with organisation_id on every row and
-- composite foreign keys (organisation_id, id). Amounts in minor units of the organisation currency.
-- Principles (identical to the desktop and Excel editions):
--   * one cash ledger (financial_transaction); balances are never stored: opening balance + movements;
--   * no financial row is ever deleted; a recorded transaction never changes: it is reversed by a linked entry;
--     the only exception is today's collection, before the daily point and the closing (collections service);
--   * nothing is dated before the start date (operations.startDate) nor on or before an account's last closing.
-- Never edit this file once delivered: add a new migration.

-- Start date of an organisation (Settings › Start and closings), null until the owner chooses it.
create function fms_start_date(p_org bigint) returns date
    language sql stable as
$$
select value::date from organisation_setting where organisation_id = p_org and setting_key = 'operations.startDate'
$$;

-- ---------------------------------------------------------------- treasury accounts (instructions §4.5)
create table financial_account (
                                   id                        bigint generated always as identity primary key,
                                   organisation_id           bigint        not null references organization (id),
                                   version                   bigint        not null default 0,
                                   name                      varchar(60)   not null,
                                   type                      varchar(15)   not null,
                                   opening_balance           bigint        not null,
                                   opening_date              date          not null,
                                   included_in_consolidated  boolean       not null default true,
                                   overdraft_allowed         boolean       not null default false,
                                   active                    boolean       not null default true,
                                   notes                     varchar(500),
                                   created_at                timestamptz   not null,
                                   updated_at                timestamptz   not null,
                                   constraint financial_account_org_id_uq unique (organisation_id, id),
                                   constraint financial_account_type check (type in ('CASH', 'MOBILE_MONEY', 'BANK', 'OTHER')),
                                   constraint financial_account_overdraft check (not overdraft_allowed or type in ('BANK', 'OTHER')),
                                   constraint financial_account_opening check (overdraft_allowed or opening_balance >= 0)
);

create unique index financial_account_name_uq on financial_account (organisation_id, lower(name));

create trigger financial_account_no_delete
    before delete on financial_account
    for each row execute function fms_forbid_change();

-- ---------------------------------------------------------------- cash ledger
create table financial_transaction (
                                       id               bigint generated always as identity primary key,
                                       organisation_id  bigint        not null references organization (id),
                                       version          bigint        not null default 0,
                                       tx_date          date          not null,
                                       recorded_at      timestamptz   not null,
                                       direction        varchar(10)   not null,
                                       category_id      bigint        not null,
                                       nature           varchar(20)   not null,
                                       account_id       bigint        not null,
                                       amount           bigint        not null,
                                       vehicle_id       bigint,
                                       driver_id        bigint,
                                       label            varchar(200),
                                       reference        varchar(60),
                                       source           varchar(20)   not null,
                                       source_id        bigint,
                                       reversal_of_id   bigint        unique,
                                       reversed_by_id   bigint        unique,
                                       user_name        varchar(100)  not null,
                                       created_at       timestamptz   not null,
                                       updated_at       timestamptz   not null,
                                       constraint financial_transaction_org_id_uq unique (organisation_id, id),
                                       constraint financial_transaction_category_fk foreign key (organisation_id, category_id)
                                           references transaction_category (organisation_id, id),
                                       constraint financial_transaction_account_fk foreign key (organisation_id, account_id)
                                           references financial_account (organisation_id, id),
                                       constraint financial_transaction_vehicle_fk foreign key (organisation_id, vehicle_id)
                                           references vehicle (organisation_id, id),
                                       constraint financial_transaction_driver_fk foreign key (organisation_id, driver_id)
                                           references driver (organisation_id, id),
                                       constraint financial_transaction_direction check (direction in ('INFLOW', 'OUTFLOW')),
                                       constraint financial_transaction_nature check (nature in ('OPERATING', 'FINANCIAL_CHARGE', 'PAYROLL',
                                                                                                 'DRIVER_ACCOUNT', 'FINANCING', 'INVESTMENT', 'TRANSFER')),
                                       constraint financial_transaction_amount check (amount > 0),
                                       constraint financial_transaction_source check (source in ('MANUAL', 'COLLECTION', 'TRANSFER', 'CASH_CLOSING',
                                                                                                 'MAINTENANCE', 'PAYROLL', 'ADVANCE', 'LOAN', 'LOAN_DISBURSEMENT', 'DEPOSIT')),
                                       constraint financial_transaction_source_id check (source = 'MANUAL' or source_id is not null),
                                       constraint financial_transaction_reversal check (reversal_of_id is null or reversed_by_id is null)
);

alter table financial_transaction
    add constraint financial_transaction_reversal_of_fk foreign key (organisation_id, reversal_of_id)
        references financial_transaction (organisation_id, id),
    add constraint financial_transaction_reversed_by_fk foreign key (organisation_id, reversed_by_id)
        references financial_transaction (organisation_id, id);

create index financial_transaction_account_date_idx on financial_transaction (account_id, tx_date);
create index financial_transaction_org_date_idx on financial_transaction (organisation_id, tx_date);
create index financial_transaction_source_idx on financial_transaction (organisation_id, source, source_id);

create trigger financial_transaction_no_delete
    before delete on financial_transaction
    for each row execute function fms_forbid_change();

-- Insert: nature and direction come from the category (reversed for a reversal); nothing before the start date.
-- Without a start date the comparison is null and nothing is refused (the application asks for it first).
create function fms_transaction_insert_checks() returns trigger
    language plpgsql as
$$
declare
    v_category transaction_category%rowtype;
begin
    select * into v_category from transaction_category where id = new.category_id;
    if v_category.nature <> new.nature then
        raise exception 'FMS: the nature of a transaction is the nature of its category' using errcode = 'P0001';
    end if;
    if (new.reversal_of_id is null and v_category.direction <> new.direction)
        or (new.reversal_of_id is not null and v_category.direction = new.direction) then
        raise exception 'FMS: the direction of a transaction is the direction of its category' using errcode = 'P0001';
    end if;
    if new.tx_date < fms_start_date(new.organisation_id) then
        raise exception 'FMS: no operation can be dated before the start date' using errcode = 'P0001';
    end if;
    if exists (select 1 from financial_account a where a.id = new.account_id and new.tx_date < a.opening_date) then
        raise exception 'FMS: no operation can be dated before the opening of its account' using errcode = 'P0001';
    end if;
    -- A closed period is locked, except for the difference of the closing itself (dated its last day).
    if exists (select 1 from cash_closing c
               where c.account_id = new.account_id and c.status = 'CLOSED' and c.closing_date >= new.tx_date
                 and not (new.source = 'CASH_CLOSING' and new.source_id = c.id)) then
        raise exception 'FMS: closed period for this account: no operation can be dated in it' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

-- Always fixed: date, direction, category, nature, source, recording, author, reversal link; reversed_by_id goes
-- once from null to a value. Amount, account, vehicle, driver, label, reference: only for a collection not reversed
-- (today's collection, controlled by the service) and never in a closed period.
create function fms_transaction_immutable() returns trigger
    language plpgsql as
$$
begin
    if new.organisation_id <> old.organisation_id or new.tx_date <> old.tx_date or new.direction <> old.direction
        or new.category_id <> old.category_id or new.nature <> old.nature or new.source <> old.source
        or new.source_id is distinct from old.source_id or new.recorded_at <> old.recorded_at
        or new.user_name <> old.user_name or new.reversal_of_id is distinct from old.reversal_of_id
        or (old.reversed_by_id is not null and new.reversed_by_id is distinct from old.reversed_by_id) then
        raise exception 'FMS: a recorded transaction cannot change: reverse it' using errcode = 'P0001';
    end if;
    if (new.amount <> old.amount or new.account_id <> old.account_id
        or new.vehicle_id is distinct from old.vehicle_id or new.driver_id is distinct from old.driver_id
        or new.label is distinct from old.label or new.reference is distinct from old.reference) then
        if old.source <> 'COLLECTION' or old.reversed_by_id is not null or old.reversal_of_id is not null then
            raise exception 'FMS: a recorded transaction cannot change: reverse it' using errcode = 'P0001';
        end if;
        if (new.amount <> old.amount or new.account_id <> old.account_id)
            and exists (select 1 from cash_closing c
                        where c.account_id in (old.account_id, new.account_id) and c.status = 'CLOSED'
                          and c.closing_date >= old.tx_date) then
            raise exception 'FMS: closed period for this account: the operation cannot change' using errcode = 'P0001';
        end if;
    end if;
    return new;
end;
$$;

-- ---------------------------------------------------------------- internal transfers
create table account_transfer (
                                  id                  bigint generated always as identity primary key,
                                  organisation_id     bigint        not null references organization (id),
                                  version             bigint        not null default 0,
                                  transfer_date       date          not null,
                                  from_account_id     bigint        not null,
                                  to_account_id       bigint        not null,
                                  amount              bigint        not null,
                                  fee                 bigint,
                                  label               varchar(200),
                                  reference           varchar(60),
                                  out_transaction_id  bigint,
                                  in_transaction_id   bigint,
                                  fee_transaction_id  bigint,
                                  status              varchar(10)   not null,
                                  reversal_reason     varchar(300),
                                  user_name           varchar(100)  not null,
                                  created_at          timestamptz   not null,
                                  updated_at          timestamptz   not null,
                                  constraint account_transfer_from_fk foreign key (organisation_id, from_account_id)
                                      references financial_account (organisation_id, id),
                                  constraint account_transfer_to_fk foreign key (organisation_id, to_account_id)
                                      references financial_account (organisation_id, id),
                                  constraint account_transfer_out_fk foreign key (organisation_id, out_transaction_id)
                                      references financial_transaction (organisation_id, id),
                                  constraint account_transfer_in_fk foreign key (organisation_id, in_transaction_id)
                                      references financial_transaction (organisation_id, id),
                                  constraint account_transfer_fee_fk foreign key (organisation_id, fee_transaction_id)
                                      references financial_transaction (organisation_id, id),
                                  constraint account_transfer_accounts check (from_account_id <> to_account_id),
                                  constraint account_transfer_amounts check (amount > 0 and (fee is null or fee >= 0)),
                                  constraint account_transfer_status check ((status = 'VALID' and reversal_reason is null)
                                      or (status = 'REVERSED' and reversal_reason is not null))
);

create index account_transfer_org_date_idx on account_transfer (organisation_id, transfer_date);

create trigger account_transfer_no_delete
    before delete on account_transfer
    for each row execute function fms_forbid_change();

-- Allowed: linking the entries once (just after the insert), then VALID -> REVERSED with a reason.
create function fms_transfer_frozen() returns trigger
    language plpgsql as
$$
begin
    if old.status = 'REVERSED' or new.organisation_id <> old.organisation_id or new.amount <> old.amount
        or new.from_account_id <> old.from_account_id or new.to_account_id <> old.to_account_id
        or new.transfer_date <> old.transfer_date or new.fee is distinct from old.fee
        or (old.out_transaction_id is not null and new.out_transaction_id is distinct from old.out_transaction_id)
        or (old.in_transaction_id is not null and new.in_transaction_id is distinct from old.in_transaction_id)
        or (old.fee_transaction_id is not null and new.fee_transaction_id is distinct from old.fee_transaction_id)
    then
        raise exception 'FMS: a recorded transfer cannot change: reverse it' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger account_transfer_frozen
    before update on account_transfer
    for each row execute function fms_transfer_frozen();

-- ---------------------------------------------------------------- cash closings by period
create table cash_closing (
                              id                         bigint generated always as identity primary key,
                              organisation_id            bigint        not null references organization (id),
                              version                    bigint        not null default 0,
                              account_id                 bigint        not null,
                              period_start               date          not null,
                              closing_date               date          not null,
                              opening_balance            bigint        not null,
                              inflows                    bigint        not null,
                              outflows                   bigint        not null,
                              transfers_in               bigint        not null,
                              transfers_out              bigint        not null,
                              expected                   bigint        not null,
                              actual                     bigint        not null,
                              difference                 bigint        not null,
                              explanation                varchar(300),
                              difference_transaction_id  bigint,
                              cashier                    varchar(100)  not null,
                              closed_at                  timestamptz   not null,
                              status                     varchar(10)   not null,
                              reopen_reason              varchar(300),
                              reopened_at                timestamptz,
                              created_at                 timestamptz   not null,
                              updated_at                 timestamptz   not null,
                              constraint cash_closing_account_fk foreign key (organisation_id, account_id)
                                  references financial_account (organisation_id, id),
                              constraint cash_closing_difference_fk foreign key (organisation_id, difference_transaction_id)
                                  references financial_transaction (organisation_id, id),
                              constraint cash_closing_period check (period_start <= closing_date),
                              constraint cash_closing_flows check (inflows >= 0 and outflows >= 0 and transfers_in >= 0 and transfers_out >= 0),
                              constraint cash_closing_expected check (expected = opening_balance + inflows - outflows + transfers_in - transfers_out),
                              constraint cash_closing_difference check (difference = actual - expected),
                              constraint cash_closing_explained check (difference = 0 or explanation is not null),
                              constraint cash_closing_status check ((status = 'CLOSED' and reopen_reason is null)
                                  or (status = 'REOPENED' and reopen_reason is not null))
);

create unique index cash_closing_closed_uq on cash_closing (account_id, closing_date) where status = 'CLOSED';
create index cash_closing_org_idx on cash_closing (organisation_id, account_id, closing_date);

create trigger cash_closing_no_delete
    before delete on cash_closing
    for each row execute function fms_forbid_change();

-- Allowed: the link to the difference entry (once), then CLOSED -> REOPENED (with a reason). Figures never change.
create function fms_closing_frozen() returns trigger
    language plpgsql as
$$
begin
    if old.status = 'REOPENED' or new.organisation_id <> old.organisation_id or new.account_id <> old.account_id
        or new.closing_date <> old.closing_date or new.period_start <> old.period_start
        or new.actual <> old.actual or new.expected <> old.expected or new.difference <> old.difference
        or (old.difference_transaction_id is not null
            and new.difference_transaction_id is distinct from old.difference_transaction_id) then
        raise exception 'FMS: a closing cannot change; only the last one can be reopened' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger cash_closing_frozen
    before update on cash_closing
    for each row execute function fms_closing_frozen();

-- The ledger triggers read cash_closing: created once both tables exist.
create trigger financial_transaction_insert_checks
    before insert on financial_transaction
    for each row execute function fms_transaction_insert_checks();

create trigger financial_transaction_immutable
    before update on financial_transaction
    for each row execute function fms_transaction_immutable();

-- An account keeps its opening balance, opening date and type once it has movements or closings.
create function fms_account_opening_frozen() returns trigger
    language plpgsql as
$$
begin
    if new.organisation_id <> old.organisation_id then
        raise exception 'FMS: an account cannot change organisation' using errcode = 'P0001';
    end if;
    if (new.opening_balance <> old.opening_balance or new.opening_date <> old.opening_date or new.type <> old.type)
        and (exists (select 1 from financial_transaction t where t.account_id = old.id)
            or exists (select 1 from cash_closing c where c.account_id = old.id)) then
        raise exception 'FMS: the account has movements: opening balance, opening date and type are fixed'
            using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger financial_account_opening_frozen
    before update on financial_account
    for each row execute function fms_account_opening_frozen();

-- ---------------------------------------------------------------- driver collections (instructions §4.3)
create table collection_entry (
                                  id              bigint generated always as identity primary key,
                                  organisation_id bigint        not null references organization (id),
                                  version         bigint        not null default 0,
                                  entry_date      date          not null,
                                  recorded_at     timestamptz   not null,
                                  driver_id       bigint        not null,
                                  vehicle_id      bigint        not null,
                                  account_id      bigint        not null,
                                  amount          bigint        not null,
                                  kind            varchar(15)   not null,
                                  status          varchar(10)   not null,
                                  origin_id       bigint        unique,
                                  transaction_id  bigint,
                                  cashier         varchar(100)  not null,
                                  reason          varchar(300),
                                  notes           varchar(500),
                                  created_at      timestamptz   not null,
                                  updated_at      timestamptz   not null,
                                  constraint collection_entry_org_id_uq unique (organisation_id, id),
                                  constraint collection_entry_driver_fk foreign key (organisation_id, driver_id) references driver (organisation_id, id),
                                  constraint collection_entry_vehicle_fk foreign key (organisation_id, vehicle_id)
                                      references vehicle (organisation_id, id),
                                  constraint collection_entry_account_fk foreign key (organisation_id, account_id)
                                      references financial_account (organisation_id, id),
                                  constraint collection_entry_transaction_fk foreign key (organisation_id, transaction_id)
                                      references financial_transaction (organisation_id, id),
                                  constraint collection_entry_amount check (amount > 0),
                                  constraint collection_entry_kind check (kind in ('COLLECTION', 'CREDIT_NOTE')),
                                  constraint collection_entry_status check (status in ('VALID', 'CREDITED')),
                                  constraint collection_entry_credit_note check ((kind = 'COLLECTION' and origin_id is null)
                                      or (kind = 'CREDIT_NOTE' and origin_id is not null and status = 'VALID' and reason is not null))
);

alter table collection_entry
    add constraint collection_entry_origin_fk foreign key (organisation_id, origin_id)
        references collection_entry (organisation_id, id);

create index collection_entry_org_date_idx on collection_entry (organisation_id, entry_date, driver_id);
create index collection_entry_driver_idx on collection_entry (driver_id, entry_date);

create trigger collection_entry_no_delete
    before delete on collection_entry
    for each row execute function fms_forbid_change();

create function fms_collection_checks() returns trigger
    language plpgsql as
$$
begin
    if tg_op = 'INSERT' then
        if new.entry_date < fms_start_date(new.organisation_id) then
            raise exception 'FMS: no collection can be dated before the start date' using errcode = 'P0001';
        end if;
        return new;
    end if;
    if new.organisation_id <> old.organisation_id or new.kind <> old.kind
        or new.origin_id is distinct from old.origin_id or new.entry_date <> old.entry_date
        or new.recorded_at <> old.recorded_at or old.status = 'CREDITED'
        or (old.kind = 'CREDIT_NOTE' and old.transaction_id is not null)
        or (old.transaction_id is not null and new.transaction_id is distinct from old.transaction_id) then
        raise exception 'FMS: this collection cannot change anymore: issue a credit note' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger collection_entry_checks
    before insert or update on collection_entry
    for each row execute function fms_collection_checks();

-- ---------------------------------------------------------------- daily points
create table daily_point (
                             id              bigint generated always as identity primary key,
                             organisation_id bigint        not null references organization (id),
                             version         bigint        not null default 0,
                             point_date      date          not null,
                             driver_id       bigint        not null,
                             vehicle_id      bigint,
                             expected        bigint        not null,
                             received        bigint        not null,
                             difference      bigint        not null,
                             situation       varchar(10)   not null,
                             reason          varchar(300),
                             validated_by    varchar(100)  not null,
                             validated_at    timestamptz   not null,
                             created_at      timestamptz   not null,
                             updated_at      timestamptz   not null,
                             constraint daily_point_org_id_uq unique (organisation_id, id),
                             constraint daily_point_driver_fk foreign key (organisation_id, driver_id) references driver (organisation_id, id),
                             constraint daily_point_vehicle_fk foreign key (organisation_id, vehicle_id) references vehicle (organisation_id, id),
                             constraint daily_point_driver_day_uq unique (driver_id, point_date),
                             constraint daily_point_expected check (expected >= 0),
                             constraint daily_point_difference check (difference = received - expected),
                             constraint daily_point_situation check (situation in ('NORMAL', 'EXEMPT')),
                             constraint daily_point_exempt check (situation = 'NORMAL' or (expected = 0 and reason is not null))
);

create index daily_point_org_date_idx on daily_point (organisation_id, point_date);

create trigger daily_point_frozen
    before update or delete on daily_point
    for each row execute function fms_forbid_change();

-- ---------------------------------------------------------------- driver accounts (what the driver owes)
-- + increases the debt (shortage, advance paid, other debt); - decreases it (surplus, payroll recovery, repayment).
create table driver_ledger (
                               id              bigint generated always as identity primary key,
                               organisation_id bigint        not null references organization (id),
                               entry_date      date          not null,
                               recorded_at     timestamptz   not null,
                               driver_id       bigint        not null,
                               rubric          varchar(15)   not null,
                               amount          bigint        not null,
                               source          varchar(20)   not null,
                               source_id       bigint,
                               label           varchar(200)  not null,
                               user_name       varchar(100)  not null,
                               created_at      timestamptz   not null,
                               constraint driver_ledger_driver_fk foreign key (organisation_id, driver_id) references driver (organisation_id, id),
                               constraint driver_ledger_rubric check (rubric in ('SHORTAGE', 'ADVANCE', 'OTHER_DEBT')),
                               constraint driver_ledger_amount check (amount <> 0),
                               constraint driver_ledger_source check (source in ('DAILY_POINT', 'REGULARISATION', 'ADVANCE', 'ADVANCE_REPAYMENT',
                                                                                 'PAYROLL', 'MANUAL', 'OPENING', 'DEPOSIT')),
                               constraint driver_ledger_source_id check (source = 'MANUAL' or source_id is not null)
);

create index driver_ledger_driver_idx on driver_ledger (organisation_id, driver_id, entry_date);
create index driver_ledger_source_idx on driver_ledger (organisation_id, source, source_id);

create trigger driver_ledger_frozen
    before update or delete on driver_ledger
    for each row execute function fms_forbid_change();

-- ---------------------------------------------------------------- payment of interventions (ADR SaaS-005 #4)
-- A payment is an outflow "Maintenance and repairs" (source MAINTENANCE, source_id = intervention), one or several,
-- never beyond the cost. A paid intervention cannot be cancelled and its cost cannot go below what was paid.
create function fms_maintenance_paid(p_event bigint) returns bigint
    language sql stable as
$$
select coalesce(sum(amount), 0) from financial_transaction
where source = 'MAINTENANCE' and source_id = p_event and reversal_of_id is null and reversed_by_id is null
$$;

create function fms_maintenance_payment_checks() returns trigger
    language plpgsql as
$$
declare
    v_event maintenance_event%rowtype;
begin
    if new.source <> 'MAINTENANCE' or new.reversal_of_id is not null then
        return new;
    end if;
    select * into v_event from maintenance_event e
    where e.id = new.source_id and e.organisation_id = new.organisation_id;
    if not found or v_event.status <> 'RECORDED' then
        raise exception 'FMS: a payment must belong to a recorded intervention' using errcode = 'P0001';
    end if;
    if fms_maintenance_paid(v_event.id) + new.amount > v_event.cost then
        raise exception 'FMS: an intervention is never paid beyond its cost' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger financial_transaction_maintenance_payment
    before insert on financial_transaction
    for each row execute function fms_maintenance_payment_checks();

create function fms_maintenance_event_paid_checks() returns trigger
    language plpgsql as
$$
declare
    v_paid bigint := fms_maintenance_paid(old.id);
begin
    if v_paid > 0 and new.status = 'CANCELLED' then
        raise exception 'FMS: a paid intervention cannot be cancelled' using errcode = 'P0001';
    end if;
    if new.cost < v_paid then
        raise exception 'FMS: the cost of an intervention cannot go below what was paid' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger maintenance_event_paid_checks
    before update on maintenance_event
    for each row execute function fms_maintenance_event_paid_checks();

-- ---------------------------------------------------------------- delivered accounts
-- Cash, MTN Mobile Money and Airtel Money, balance 0, opened at the start date (today if it is not chosen yet).
-- Separate function so V5 and V7 stay untouched: OrganisationDefaults calls it for a new organisation; run here for
-- the organisations that already exist. An organisation that already has accounts gets nothing.
create function fms_seed_organisation_treasury(p_org bigint) returns integer
    language plpgsql as
$$
declare
    v_rows   integer;
    v_zone   varchar(60);
    v_open   date;
begin
    if exists (select 1 from financial_account where organisation_id = p_org) then
        return 0;
    end if;
    select time_zone into v_zone from organization where id = p_org;
    v_open := coalesce(fms_start_date(p_org), (now() at time zone coalesce(v_zone, 'Africa/Brazzaville'))::date);
    insert into financial_account (organisation_id, name, type, opening_balance, opening_date, created_at, updated_at)
    values (p_org, 'Caisse',           'CASH',         0, v_open, now(), now()),
           (p_org, 'MTN Mobile Money', 'MOBILE_MONEY', 0, v_open, now(), now()),
           (p_org, 'Airtel Money',     'MOBILE_MONEY', 0, v_open, now(), now());
    get diagnostics v_rows = row_count;
    return v_rows;
end;
$$;

select fms_seed_organisation_treasury(id) from organization;
