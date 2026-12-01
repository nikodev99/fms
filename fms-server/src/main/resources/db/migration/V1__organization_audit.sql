-- FMS SaaS — tenants and audit journal.
-- Every business table carries organisation_id. Money is stored in minor units (BIGINT) of the organisation currency.

create table organization (
                              id               bigint generated always as identity primary key,
                              name             varchar(120) not null,
                              currency         varchar(3)   not null default 'XAF',
                              currency_digits  smallint     not null default 0,
                              time_zone        varchar(60)  not null default 'Africa/Brazzaville',
                              created_at       timestamptz  not null default now(),
                              updated_at       timestamptz  not null default now(),
                              constraint organisation_currency_format check (currency ~ '^[A-Z]{3}$'),
                              constraint organisation_currency_digits check (currency_digits between 0 and 4)
);

-- Immutable audit journal (instructions §15). Written in the same transaction as the change it records.
create table audit_log (
                           id               bigint generated always as identity primary key,
                           organisation_id  bigint       not null references organization (id),
                           entity_type      varchar(40)  not null,
                           entity_id        bigint       not null,
                           action           varchar(20)  not null,
                           actor            varchar(100) not null,
                           reason           text,
                           before_data      jsonb,
                           after_data       jsonb,
                           occurred_at      timestamptz  not null default now(),
                           constraint audit_log_action check (action in ('CREATE', 'UPDATE', 'DELETE'))
);

create index audit_log_entity_idx on audit_log (organisation_id, entity_type, entity_id, occurred_at desc);

create function fms_forbid_change() returns trigger
    language plpgsql as
$$
begin
    raise exception 'FMS: % on table % is not allowed', tg_op, tg_table_name using errcode = 'P0001';
end;
$$;

create trigger audit_log_immutable
    before update or delete on audit_log
    for each row execute function fms_forbid_change();
