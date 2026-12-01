-- Vehicles and user-defined vehicle categories (instructions §4.1; desktop ADR-002 §1, ADR-004 §1).
-- Same rules as the desktop: categories are per organisation, deletable only when unused (else deactivated);
-- vehicles are never deleted (status INACTIVE or SOLD instead).

create table vehicle_category (
                                  id               bigint generated always as identity primary key,
                                  organisation_id  bigint      not null references organization (id),
                                  version          bigint      not null default 0,
                                  name             varchar(40) not null,
                                  sort_order       integer     not null default 0,
                                  active           boolean     not null default true,
                                  created_at       timestamptz not null,
                                  updated_at       timestamptz not null,
                                  constraint vehicle_category_sort check (sort_order between 0 and 999),
    -- target of the composite foreign key below: a vehicle can only use a category of its own organisation
                                  constraint vehicle_category_org_id_uq unique (organisation_id, id)
);

create unique index vehicle_category_name_uq on vehicle_category (organisation_id, lower(name));

create table vehicle (
                         id                  bigint generated always as identity primary key,
                         organisation_id     bigint        not null references organization (id),
                         version             bigint        not null default 0,
                         registration        varchar(20)   not null,
                         make                varchar(40)   not null,
                         model               varchar(40)   not null,
                         category_id         bigint        not null,
                         status              varchar(30)   not null,
                         acquisition_date    date,
                         service_date        date          not null,
                         acquisition_method  varchar(10),
                         purchase_price      bigint,
                         current_mileage     bigint,
                         repair_threshold    bigint,
                         notes               varchar(1000),
                         created_at          timestamptz   not null,
                         updated_at          timestamptz   not null,
    -- registrations are stored normalised (upper case, single spaces) by VehicleRules
                         constraint vehicle_registration_uq unique (organisation_id, registration),
                         constraint vehicle_category_fk foreign key (organisation_id, category_id)
                             references vehicle_category (organisation_id, id),
                         constraint vehicle_status check (status in
                                                          ('ACTIVE', 'UNDER_MAINTENANCE', 'TEMPORARILY_UNAVAILABLE', 'IMMOBILISED', 'SOLD', 'INACTIVE')),
                         constraint vehicle_acquisition_method check (acquisition_method is null
                             or acquisition_method in ('CASH', 'LOAN', 'OTHER')),
                         constraint vehicle_amounts_non_negative check ((purchase_price is null or purchase_price >= 0)
                             and (repair_threshold is null or repair_threshold >= 0)
                             and (current_mileage is null or current_mileage >= 0)),
                         constraint vehicle_service_after_acquisition check (acquisition_date is null or service_date >= acquisition_date)
);

create index vehicle_org_status_idx on vehicle (organisation_id, status);
create index vehicle_category_idx on vehicle (organisation_id, category_id);

create trigger vehicle_no_delete
    before delete on vehicle
    for each row execute function fms_forbid_change();
