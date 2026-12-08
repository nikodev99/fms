-- FMS SaaS — drivers, assignments, maintenance plans and interventions, fleet documents and their files
-- (ADR SaaS-005). Same tables and safety nets as the desktop migrations V005, V006 and V008, with organisation_id on
-- every row and composite foreign keys (organisation_id, id) so a row can only point at a row of its own organisation.
-- Amounts in minor units of the organisation currency, rates in basis points (1 % = 100).
-- Never edit this file once delivered: add a new migration.

-- Targets of the composite foreign keys below.
alter table vehicle add constraint vehicle_org_id_uq unique (organisation_id, id);
alter table stored_file add constraint stored_file_org_id_uq unique (organisation_id, id);

-- ---------------------------------------------------------------- drivers (instructions §4.2, pay agreement §4.7)
-- Only the AGREEMENT is stored; balances (advances, shortages, debts, deposit paid) will come from movements.
create table driver (
                        id                  bigint generated always as identity primary key,
                        organisation_id     bigint        not null references organization (id),
                        version             bigint        not null default 0,
                        last_name           varchar(60)   not null,
                        first_name          varchar(60)   not null,
                        phone               varchar(30)   not null,
                        address             varchar(200),
                        id_number           varchar(40),
                        hire_date           date,
                        status              varchar(10)   not null,
                        pay_scheme          varchar(25)   not null,
                        fixed_salary        bigint,
                        commission_bp       integer,
                        daily_target        bigint,
                        deposit_agreed      bigint,
                        cnss_subject        boolean       not null default false,
                        cnss_number         varchar(30),
                        its_subject         boolean       not null default true,
                        marital_status      varchar(10),
                        dependent_children  integer,
                        notes               varchar(1000),
                        created_at          timestamptz   not null,
                        updated_at          timestamptz   not null,
                        constraint driver_org_id_uq unique (organisation_id, id),
                        constraint driver_status check (status in ('ACTIVE', 'SUSPENDED', 'LEFT')),
                        constraint driver_pay_scheme check (pay_scheme in ('FIXED', 'PERCENTAGE', 'FIXED_PLUS_COMMISSION')),
                        constraint driver_pay_agreement check (
                            (pay_scheme = 'FIXED' and fixed_salary is not null and commission_bp is null)
                                or (pay_scheme = 'PERCENTAGE' and commission_bp is not null and fixed_salary is null)
                                or (pay_scheme = 'FIXED_PLUS_COMMISSION' and fixed_salary is not null and commission_bp is not null)),
                        constraint driver_amounts check ((fixed_salary is null or fixed_salary > 0)
                            and (commission_bp is null or commission_bp between 1 and 10000)
                            and (daily_target is null or daily_target >= 0)
                            and (deposit_agreed is null or deposit_agreed >= 0)),
                        constraint driver_marital_status check (marital_status is null
                            or marital_status in ('SINGLE', 'MARRIED', 'DIVORCED', 'WIDOWED')),
                        constraint driver_children check (dependent_children is null or dependent_children between 0 and 30)
);

create index driver_org_status_idx on driver (organisation_id, status);

create trigger driver_no_delete
    before delete on driver
    for each row execute function fms_forbid_change();

-- ---------------------------------------------------------------- assignments driver <-> vehicle
-- Historised: never deleted, ended with end_date (last day included). Driver, vehicle and role are fixed.
create table driver_assignment (
                                   id               bigint generated always as identity primary key,
                                   organisation_id  bigint        not null references organization (id),
                                   version          bigint        not null default 0,
                                   driver_id        bigint        not null,
                                   vehicle_id       bigint        not null,
                                   role             varchar(15)   not null,
                                   start_date       date          not null,
                                   end_date         date,
                                   expected_daily   bigint,
                                   notes            varchar(500),
                                   created_at       timestamptz   not null,
                                   updated_at       timestamptz   not null,
                                   constraint driver_assignment_driver_fk foreign key (organisation_id, driver_id) references driver (organisation_id, id),
                                   constraint driver_assignment_vehicle_fk foreign key (organisation_id, vehicle_id)
                                       references vehicle (organisation_id, id),
                                   constraint driver_assignment_role check (role in ('PRIMARY', 'REPLACEMENT', 'NIGHT')),
                                   constraint driver_assignment_dates check (end_date is null or end_date >= start_date),
                                   constraint driver_assignment_expected check (expected_daily is null or expected_daily >= 0)
);

create index driver_assignment_vehicle_idx on driver_assignment (organisation_id, vehicle_id, start_date);
create index driver_assignment_driver_idx on driver_assignment (organisation_id, driver_id, start_date);

-- Safety nets (the full overlap rule is AssignmentRules, checked by the service): one open PRIMARY per vehicle and
-- per driver.
create unique index driver_assignment_open_primary_vehicle_uq on driver_assignment (vehicle_id)
    where role = 'PRIMARY' and end_date is null;
create unique index driver_assignment_open_primary_driver_uq on driver_assignment (driver_id)
    where role = 'PRIMARY' and end_date is null;

create function fms_assignment_fixed_parties() returns trigger
    language plpgsql as
$$
begin
    if new.driver_id <> old.driver_id or new.vehicle_id <> old.vehicle_id or new.role <> old.role
        or new.organisation_id <> old.organisation_id then
        raise exception 'FMS: driver, vehicle and role of an assignment cannot change' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger driver_assignment_fixed_parties
    before update on driver_assignment
    for each row execute function fms_assignment_fixed_parties();

create trigger driver_assignment_no_delete
    before delete on driver_assignment
    for each row execute function fms_forbid_change();

-- ---------------------------------------------------------------- maintenance plans (instructions §9)
-- last_done_* = REFERENCE typed by the user (e.g. last service before FMS). The due date is computed with the
-- interventions (MaintenancePlanRules.withHistory): nothing is copied back into the plan.
create table maintenance_plan (
                                  id               bigint generated always as identity primary key,
                                  organisation_id  bigint        not null references organization (id),
                                  version          bigint        not null default 0,
                                  vehicle_id       bigint        not null,
                                  type_id          bigint        not null,
                                  interval_days    bigint,
                                  interval_km      bigint,
                                  last_done_date   date,
                                  last_done_km     bigint,
                                  active           boolean       not null default true,
                                  notes            varchar(500),
                                  created_at       timestamptz   not null,
                                  updated_at       timestamptz   not null,
                                  constraint maintenance_plan_vehicle_fk foreign key (organisation_id, vehicle_id)
                                      references vehicle (organisation_id, id),
                                  constraint maintenance_plan_type_fk foreign key (organisation_id, type_id)
                                      references maintenance_type (organisation_id, id),
                                  constraint maintenance_plan_interval check (interval_days is not null or interval_km is not null),
                                  constraint maintenance_plan_values check ((interval_days is null or interval_days > 0)
                                      and (interval_km is null or interval_km > 0) and (last_done_km is null or last_done_km >= 0))
);

create unique index maintenance_plan_active_uq on maintenance_plan (organisation_id, vehicle_id, type_id)
    where active;

-- ---------------------------------------------------------------- interventions (service / repair)
-- kind is copied from the type when the intervention is recorded. Never deleted: cancelled with a reason, then frozen.
-- The PAYMENT is not recorded yet (Treasury module, ADR SaaS-005 #4).
create table maintenance_event (
                                   id               bigint generated always as identity primary key,
                                   organisation_id  bigint        not null references organization (id),
                                   version          bigint        not null default 0,
                                   vehicle_id       bigint        not null,
                                   type_id          bigint        not null,
                                   kind             varchar(10)   not null,
                                   event_date       date          not null,
                                   mileage          bigint,
                                   description      varchar(200),
                                   supplier         varchar(100),
                                   cost             bigint        not null,
                                   status           varchar(10)   not null,
                                   cancel_reason    varchar(300),
                                   notes            varchar(1000),
                                   created_at       timestamptz   not null,
                                   updated_at       timestamptz   not null,
                                   constraint maintenance_event_vehicle_fk foreign key (organisation_id, vehicle_id)
                                       references vehicle (organisation_id, id),
                                   constraint maintenance_event_type_fk foreign key (organisation_id, type_id)
                                       references maintenance_type (organisation_id, id),
                                   constraint maintenance_event_kind check (kind in ('SERVICE', 'REPAIR')),
                                   constraint maintenance_event_status check (status in ('RECORDED', 'CANCELLED')),
                                   constraint maintenance_event_cancel check ((status = 'RECORDED' and cancel_reason is null)
                                       or (status = 'CANCELLED' and cancel_reason is not null)),
                                   constraint maintenance_event_values check (cost >= 0 and (mileage is null or mileage >= 0))
);

create index maintenance_event_vehicle_idx on maintenance_event (organisation_id, vehicle_id, event_date);

create trigger maintenance_event_no_delete
    before delete on maintenance_event
    for each row execute function fms_forbid_change();

create function fms_maintenance_event_frozen() returns trigger
    language plpgsql as
$$
begin
    if old.status = 'CANCELLED' then
        raise exception 'FMS: a cancelled intervention cannot change' using errcode = 'P0001';
    end if;
    if new.vehicle_id <> old.vehicle_id or new.organisation_id <> old.organisation_id then
        raise exception 'FMS: the vehicle of an intervention cannot change' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger maintenance_event_frozen
    before update on maintenance_event
    for each row execute function fms_maintenance_event_frozen();

-- ---------------------------------------------------------------- fleet documents (instructions §8)
-- A renewal creates a new document (replaces_id = the replaced one); the old one becomes superseded and stays in the
-- history. Current document = not superseded (one per owner and type). A document typed by mistake can be deleted
-- only while it is the current one (its predecessor becomes current again).
create table fleet_document (
                                id               bigint generated always as identity primary key,
                                organisation_id  bigint        not null references organization (id),
                                version          bigint        not null default 0,
                                type_id          bigint        not null,
                                subject          varchar(10)   not null,
                                vehicle_id       bigint,
                                driver_id        bigint,
                                number           varchar(60),
                                issuer           varchar(80),
                                issued_on        date,
                                expires_on       date,
                                replaces_id      bigint        unique references fleet_document (id),
                                superseded       boolean       not null default false,
                                notes            varchar(500),
                                created_at       timestamptz   not null,
                                updated_at       timestamptz   not null,
                                constraint fleet_document_org_id_uq unique (organisation_id, id),
                                constraint fleet_document_type_fk foreign key (organisation_id, type_id)
                                    references document_type (organisation_id, id),
                                constraint fleet_document_vehicle_fk foreign key (organisation_id, vehicle_id)
                                    references vehicle (organisation_id, id),
                                constraint fleet_document_driver_fk foreign key (organisation_id, driver_id)
                                    references driver (organisation_id, id),
                                constraint fleet_document_subject check ((subject = 'VEHICLE' and vehicle_id is not null and driver_id is null)
                                    or (subject = 'DRIVER' and driver_id is not null and vehicle_id is null)),
                                constraint fleet_document_dates check (expires_on is null or issued_on is null or expires_on >= issued_on),
                                constraint fleet_document_not_self check (replaces_id is null or replaces_id <> id)
);

create unique index fleet_document_current_vehicle_uq on fleet_document (type_id, vehicle_id)
    where not superseded and vehicle_id is not null;
create unique index fleet_document_current_driver_uq on fleet_document (type_id, driver_id)
    where not superseded and driver_id is not null;
create index fleet_document_org_expiry_idx on fleet_document (organisation_id, expires_on);

create function fms_fleet_document_checks() returns trigger
    language plpgsql as
$$
begin
    if tg_op = 'INSERT' then
        if (select t.subject from document_type t where t.id = new.type_id) is distinct from new.subject then
            raise exception 'FMS: the document type does not match the owner' using errcode = 'P0001';
        end if;
    elsif new.type_id <> old.type_id or new.subject <> old.subject or new.organisation_id <> old.organisation_id
        or new.vehicle_id is distinct from old.vehicle_id or new.driver_id is distinct from old.driver_id then
        raise exception 'FMS: the type and owner of a document cannot change' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

create trigger fleet_document_checks
    before insert or update on fleet_document
    for each row execute function fms_fleet_document_checks();

-- Attachments of a document (scan, photo front/back). Removing one deletes the link and the stored file.
create table document_file (
                               id               bigint generated always as identity primary key,
                               organisation_id  bigint        not null references organization (id),
                               document_id      bigint        not null,
                               file_id          bigint        not null unique,
                               created_at       timestamptz   not null,
                               constraint document_file_document_fk foreign key (organisation_id, document_id)
                                   references fleet_document (organisation_id, id),
                               constraint document_file_file_fk foreign key (organisation_id, file_id) references stored_file (organisation_id, id)
);

create index document_file_document_idx on document_file (document_id);

-- Driver documents: the medical certificate (mandatory by default, adjustable in Settings), as the desktop V008 adds
-- it. Separate function so V5's fms_seed_organisation_settings stays untouched: the server calls both when an
-- organisation is created (OrganisationDefaults); run here for the organisations that already exist.
create function fms_seed_organisation_fleet(p_org bigint) returns integer
    language plpgsql as
$$
declare
    v_rows integer;
begin
    insert into document_type (organisation_id, name, subject, mandatory, created_at, updated_at)
    select p_org, 'Certificat médical', 'DRIVER', true, now(), now()
    where not exists (select 1 from document_type t
                      where t.organisation_id = p_org and t.subject = 'DRIVER'
                        and lower(t.name) = lower('Certificat médical'));
    get diagnostics v_rows = row_count;
    return v_rows;
end;
$$;

select fms_seed_organisation_fleet(id) from organization;
