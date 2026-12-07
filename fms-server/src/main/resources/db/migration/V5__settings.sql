-- FMS SaaS — settings (ADR SaaS-003): the desktop's Paramètres, per organisation.
-- Same tables, constraints and delivered values as the desktop migrations V004, V007, V008 and V009, with
-- organisation_id on every row. Rates in basis points (1 % = 100), amounts in minor units of the organisation currency.
-- Reference data is never deleted once used: the foreign keys of the future modules refuse it (desktop ADR-002 #2).
-- Never edit this file once delivered: add a new migration.

-- ---------------------------------------------------------------- organisation: country and optimistic lock
alter table organization
    add column country varchar(2) not null default 'CG',
    add column version bigint     not null default 0,
    add constraint organisation_country_format check (country ~ '^[A-Z]{2}$');

-- ---------------------------------------------------------------- simple settings (desktop table app_setting)
-- One row per key and organisation. All keys of one settings form are written together with the same version:
-- the highest version of a form's keys is the version the client must send back (optimistic lock).
create table organisation_setting (
                                      organisation_id  bigint       not null references organization (id),
                                      setting_key      varchar(80)  not null,
                                      value            text,
                                      version          bigint       not null default 1,
                                      updated_at       timestamptz  not null,
                                      primary key (organisation_id, setting_key)
);

-- ---------------------------------------------------------------- stored files (company logo; documents later)
-- Content in the database, readable only through the application (session, organisation): no public URL.
create table stored_file (
                             id               bigint generated always as identity primary key,
                             organisation_id  bigint       not null references organization (id),
                             name             varchar(200) not null,
                             content_type     varchar(100) not null,
                             size_bytes       bigint       not null,
                             sha256           varchar(64)  not null,
                             content          bytea        not null,
                             created_at       timestamptz  not null,
                             constraint stored_file_size check (size_bytes > 0 and size_bytes = octet_length(content))
);

create index stored_file_org_idx on stored_file (organisation_id);

-- ---------------------------------------------------------------- document types (instructions §8)
create table document_type (
                               id               bigint generated always as identity primary key,
                               organisation_id  bigint       not null references organization (id),
                               version          bigint       not null default 0,
                               name             varchar(60)  not null,
                               subject          varchar(10)  not null,
                               mandatory        boolean      not null default true,
                               active           boolean      not null default true,
                               created_at       timestamptz  not null,
                               updated_at       timestamptz  not null,
                               constraint document_type_subject check (subject in ('VEHICLE', 'DRIVER')),
                               constraint document_type_org_id_uq unique (organisation_id, id)
);

create unique index document_type_name_uq on document_type (organisation_id, subject, lower(name));

-- ---------------------------------------------------------------- maintenance types (instructions §9)
create table maintenance_type (
                                  id                     bigint generated always as identity primary key,
                                  organisation_id        bigint      not null references organization (id),
                                  version                bigint      not null default 0,
                                  name                   varchar(60) not null,
                                  kind                   varchar(10) not null,
                                  default_interval_days  bigint,
                                  default_interval_km    bigint,
                                  active                 boolean     not null default true,
                                  created_at             timestamptz not null,
                                  updated_at             timestamptz not null,
                                  constraint maintenance_type_kind check (kind in ('SERVICE', 'REPAIR')),
                                  constraint maintenance_type_intervals check ((default_interval_days is null or default_interval_days > 0)
                                      and (default_interval_km is null or default_interval_km > 0)),
                                  constraint maintenance_type_org_id_uq unique (organisation_id, id)
);

create unique index maintenance_type_name_uq on maintenance_type (organisation_id, lower(name));

-- ---------------------------------------------------------------- transaction categories (instructions §4.4)
-- System categories (code not null) are fed by the modules: never changed, never deleted.
create table transaction_category (
                                      id                bigint generated always as identity primary key,
                                      organisation_id   bigint      not null references organization (id),
                                      version           bigint      not null default 0,
                                      code              varchar(30),
                                      name              varchar(60) not null,
                                      direction         varchar(10) not null,
                                      nature            varchar(20) not null,
                                      direct_entry      boolean     not null default true,
                                      requires_vehicle  boolean     not null default false,
                                      system            boolean     not null default false,
                                      active            boolean     not null default true,
                                      created_at        timestamptz not null,
                                      updated_at        timestamptz not null,
                                      constraint transaction_category_direction check (direction in ('INFLOW', 'OUTFLOW')),
                                      constraint transaction_category_nature check (nature in ('OPERATING', 'FINANCIAL_CHARGE', 'PAYROLL',
                                                                                               'DRIVER_ACCOUNT', 'FINANCING', 'INVESTMENT', 'TRANSFER')),
                                      constraint transaction_category_system_code check (system = false or code is not null),
                                      constraint transaction_category_transfer_system check (nature <> 'TRANSFER' or system = true),
                                      constraint transaction_category_org_id_uq unique (organisation_id, id)
);

create unique index transaction_category_name_uq on transaction_category (organisation_id, lower(name));
create unique index transaction_category_code_uq on transaction_category (organisation_id, code) where code is not null;

create function fms_forbid_system_category_change() returns trigger
    language plpgsql as
$$
begin
    if old.system then
        raise exception 'FMS: system transaction category % cannot be changed or deleted', old.code
            using errcode = 'P0001';
    end if;
    return case when tg_op = 'DELETE' then old else new end;
end;
$$;

create trigger transaction_category_system_locked
    before update or delete on transaction_category
    for each row execute function fms_forbid_system_category_change();

-- ---------------------------------------------------------------- payroll contributions (instructions §4.7, §19)
-- Dated: a new rate is a new row (same code, later effective date). Past rows prove the rates applied.
create table payroll_contribution (
                                      id                  bigint generated always as identity primary key,
                                      organisation_id     bigint       not null references organization (id),
                                      version             bigint       not null default 0,
                                      code                varchar(40)  not null,
                                      name                varchar(80)  not null,
                                      contribution_group  varchar(20)  not null,
                                      payer               varchar(10)  not null,
                                      rate_bp             integer      not null,
                                      monthly_ceiling     bigint,
                                      monthly_floor       bigint,
                                      enabled             boolean      not null default true,
                                      effective_from      date         not null,
                                      legal_source        varchar(300) not null,
                                      verified            boolean      not null default false,
                                      created_at          timestamptz  not null,
                                      updated_at          timestamptz  not null,
                                      constraint payroll_contribution_code check (code ~ '^[A-Z][A-Z0-9_]*$'),
                                      constraint payroll_contribution_group check (contribution_group in ('CNSS', 'CAMU', 'PAYROLL_TAX', 'OTHER')),
                                      constraint payroll_contribution_payer check (payer in ('EMPLOYEE', 'EMPLOYER')),
                                      constraint payroll_contribution_rate check (rate_bp between 0 and 10000),
                                      constraint payroll_contribution_amounts check ((monthly_ceiling is null or monthly_ceiling > 0)
                                          and (monthly_floor is null or monthly_floor >= 0)
                                          and (monthly_ceiling is null or monthly_floor is null or monthly_floor < monthly_ceiling)),
                                      constraint payroll_contribution_version_uq unique (organisation_id, code, effective_from),
                                      constraint payroll_contribution_org_id_uq unique (organisation_id, id)
);

-- ---------------------------------------------------------------- ITS scale per part (CGI art. 116 G, 1)
create table its_band (
                          id               bigint generated always as identity primary key,
                          organisation_id  bigint      not null references organization (id),
                          version          bigint      not null default 0,
                          effective_from   date        not null,
                          up_to            bigint,
                          rate_bp          integer,
                          fixed_amount     bigint,
                          created_at       timestamptz not null,
                          updated_at       timestamptz not null,
                          constraint its_band_up_to check (up_to is null or up_to > 0),
                          constraint its_band_rate check (rate_bp is null or rate_bp between 0 and 10000),
                          constraint its_band_fixed check (fixed_amount is null or fixed_amount >= 0),
                          constraint its_band_rate_or_fixed check ((rate_bp is null) <> (fixed_amount is null))
);

-- one band per limit and date; "nulls not distinct": a single open (no limit) band per date
create unique index its_band_limit_uq on its_band (organisation_id, effective_from, up_to) nulls not distinct;

-- ---------------------------------------------------------------- provisions (instructions §4.6), whole fleet
create table allocation_rule (
                                 id               bigint generated always as identity primary key,
                                 organisation_id  bigint       not null references organization (id),
                                 version          bigint       not null default 0,
                                 name             varchar(60)  not null,
                                 purpose          varchar(30)  not null,
                                 basis            varchar(30)  not null,
                                 rate_bp          integer,
                                 amount           bigint,
                                 active           boolean      not null default true,
                                 method           varchar(500) not null,
                                 created_at       timestamptz  not null,
                                 updated_at       timestamptz  not null,
                                 constraint allocation_rule_purpose check (purpose in ('MAINTENANCE', 'MAJOR_REPAIRS', 'INSURANCE_DOCUMENTS',
                                                                                       'DRIVER_PAY', 'PAYROLL_CHARGES', 'TAXES', 'LOAN_REPAYMENT', 'RESERVE', 'OWNER_INCOME', 'OTHER')),
                                 constraint allocation_rule_basis check (basis in ('COLLECTIONS_PERCENT', 'NET_COLLECTIONS_PERCENT', 'FIXED_MONTHLY',
                                                                                   'FIXED_MONTHLY_PER_VEHICLE', 'PER_KM')),
                                 constraint allocation_rule_rate check (rate_bp is null or rate_bp between 1 and 10000),
                                 constraint allocation_rule_amount check (amount is null or amount > 0),
                                 constraint allocation_rule_value check (
                                     (basis in ('COLLECTIONS_PERCENT', 'NET_COLLECTIONS_PERCENT') and rate_bp is not null and amount is null)
                                         or (basis not in ('COLLECTIONS_PERCENT', 'NET_COLLECTIONS_PERCENT') and amount is not null and rate_bp is null)),
                                 constraint allocation_rule_org_id_uq unique (organisation_id, id)
);

create unique index allocation_rule_name_uq on allocation_rule (organisation_id, lower(name));

-- ---------------------------------------------------------------- delivered values, per organisation
-- Single source of the defaults: called below for the organisations that already exist, and by the server
-- (OrganisationDefaults) when an organisation is created. Each block only runs on an empty table for that
-- organisation, so calling it twice changes nothing. Returns the number of rows inserted.
create function fms_seed_organisation_settings(p_org bigint) returns integer
    language plpgsql as
$$
declare
    v_now   timestamptz := now();
    v_count integer := 0;
    v_rows  integer;
begin
    -- Document types (desktop V004)
    if not exists (select 1 from document_type where organisation_id = p_org) then
        insert into document_type (organisation_id, name, subject, mandatory, created_at, updated_at) values
                                                                                                          (p_org, 'Assurance',                   'VEHICLE', true, v_now, v_now),
                                                                                                          (p_org, 'Vignette',                    'VEHICLE', true, v_now, v_now),
                                                                                                          (p_org, 'Contrôle technique',          'VEHICLE', true, v_now, v_now),
                                                                                                          (p_org, 'Licence de transport / taxi', 'VEHICLE', true, v_now, v_now),
                                                                                                          (p_org, 'Permis de conduire',          'DRIVER',  true, v_now, v_now);
        get diagnostics v_rows = row_count;
        v_count := v_count + v_rows;
    end if;

    -- Maintenance types (desktop V004); intervals left empty: the owner defines them
    if not exists (select 1 from maintenance_type where organisation_id = p_org) then
        insert into maintenance_type (organisation_id, name, kind, created_at, updated_at) values
                                                                                               (p_org, 'Vidange',              'SERVICE', v_now, v_now),
                                                                                               (p_org, 'Révision générale',    'SERVICE', v_now, v_now),
                                                                                               (p_org, 'Pneumatiques',         'SERVICE', v_now, v_now),
                                                                                               (p_org, 'Freins',               'SERVICE', v_now, v_now),
                                                                                               (p_org, 'Réparation mécanique', 'REPAIR',  v_now, v_now),
                                                                                               (p_org, 'Panne / dépannage',    'REPAIR',  v_now, v_now),
                                                                                               (p_org, 'Carrosserie',          'REPAIR',  v_now, v_now),
                                                                                               (p_org, 'Électricité',          'REPAIR',  v_now, v_now);
        get diagnostics v_rows = row_count;
        v_count := v_count + v_rows;
    end if;

    -- Transaction categories: the desktop set after V007, V008 and V009 (system categories = SystemCategory)
    if not exists (select 1 from transaction_category where organisation_id = p_org) then
        insert into transaction_category (organisation_id, code, name, direction, nature, direct_entry,
                                          requires_vehicle, system, created_at, updated_at) values
                                                                                                -- system (fed by the modules)
                                                                                                (p_org, 'COLLECTION',        'Versements des chauffeurs',          'INFLOW',  'OPERATING',        false, true,  true, v_now, v_now),
                                                                                                (p_org, 'TRANSFER_IN',       'Virement interne reçu',              'INFLOW',  'TRANSFER',         false, false, true, v_now, v_now),
                                                                                                (p_org, 'TRANSFER_OUT',      'Virement interne émis',              'OUTFLOW', 'TRANSFER',         false, false, true, v_now, v_now),
                                                                                                (p_org, 'CASH_SURPLUS',      'Excédent de caisse',                 'INFLOW',  'OPERATING',        false, false, true, v_now, v_now),
                                                                                                (p_org, 'CASH_SHORTAGE',     'Manquant de caisse',                 'OUTFLOW', 'OPERATING',        false, false, true, v_now, v_now),
                                                                                                (p_org, 'MAINTENANCE',       'Entretien et réparations',           'OUTFLOW', 'OPERATING',        false, true,  true, v_now, v_now),
                                                                                                (p_org, 'NET_SALARY',        'Salaires nets versés',               'OUTFLOW', 'PAYROLL',          false, false, true, v_now, v_now),
                                                                                                (p_org, 'SALARY_ADVANCE',    'Avances sur salaire',                'OUTFLOW', 'DRIVER_ACCOUNT',   false, false, true, v_now, v_now),
                                                                                                (p_org, 'ADVANCE_REPAYMENT', 'Remboursements d''avances',          'INFLOW',  'DRIVER_ACCOUNT',   false, false, true, v_now, v_now),
                                                                                                (p_org, 'BANK_FEES',         'Frais bancaires et Mobile Money',    'OUTFLOW', 'OPERATING',        true,  false, true, v_now, v_now),
                                                                                                (p_org, 'DEPOSIT_RECEIVED',  'Cautions reçues des chauffeurs',     'INFLOW',  'DRIVER_ACCOUNT',   false, false, true, v_now, v_now),
                                                                                                (p_org, 'DEPOSIT_RETURNED',  'Cautions restituées aux chauffeurs', 'OUTFLOW', 'DRIVER_ACCOUNT',   false, false, true, v_now, v_now),
                                                                                                (p_org, 'LOAN_DISBURSEMENT', 'Emprunt reçu',                       'INFLOW',  'FINANCING',        false, false, true, v_now, v_now),
                                                                                                (p_org, 'LOAN_PRINCIPAL',    'Remboursement d''emprunt (capital)', 'OUTFLOW', 'FINANCING',        false, false, true, v_now, v_now),
                                                                                                (p_org, 'LOAN_INTEREST',     'Intérêts d''emprunt',                'OUTFLOW', 'FINANCIAL_CHARGE', false, false, true, v_now, v_now),
                                                                                                (p_org, 'LOAN_INSURANCE',    'Assurance emprunteur',               'OUTFLOW', 'FINANCIAL_CHARGE', false, false, true, v_now, v_now),
                                                                                                -- editable inflows
                                                                                                (p_org, null, 'Location de véhicule',                      'INFLOW',  'OPERATING',  true, true,  false, v_now, v_now),
                                                                                                (p_org, null, 'Autres recettes d''exploitation',           'INFLOW',  'OPERATING',  true, false, false, v_now, v_now),
                                                                                                (p_org, null, 'Remboursement reçu',                        'INFLOW',  'OPERATING',  true, false, false, v_now, v_now),
                                                                                                (p_org, null, 'Apport du propriétaire',                    'INFLOW',  'FINANCING',  true, false, false, v_now, v_now),
                                                                                                (p_org, null, 'Vente de véhicule',                         'INFLOW',  'INVESTMENT', true, true,  false, v_now, v_now),
                                                                                                -- editable outflows
                                                                                                (p_org, null, 'Carburant',                                 'OUTFLOW', 'OPERATING',  true, true,  false, v_now, v_now),
                                                                                                (p_org, null, 'Assurance',                                 'OUTFLOW', 'OPERATING',  true, false, false, v_now, v_now),
                                                                                                (p_org, null, 'Documents et taxes du véhicule',            'OUTFLOW', 'OPERATING',  true, true,  false, v_now, v_now),
                                                                                                (p_org, null, 'Lavage',                                    'OUTFLOW', 'OPERATING',  true, false, false, v_now, v_now),
                                                                                                (p_org, null, 'Impôts et taxes',                           'OUTFLOW', 'OPERATING',  true, false, false, v_now, v_now),
                                                                                                (p_org, null, 'Frais administratifs',                      'OUTFLOW', 'OPERATING',  true, false, false, v_now, v_now),
                                                                                                (p_org, null, 'Charges sociales et ITS versés',            'OUTFLOW', 'PAYROLL',    true, false, false, v_now, v_now),
                                                                                                (p_org, null, 'Salaires des mois antérieurs au démarrage', 'OUTFLOW', 'PAYROLL',    true, false, false, v_now, v_now),
                                                                                                (p_org, null, 'Prélèvement du propriétaire',               'OUTFLOW', 'FINANCING',  true, false, false, v_now, v_now),
                                                                                                (p_org, null, 'Achat de véhicule',                         'OUTFLOW', 'INVESTMENT', true, true,  false, v_now, v_now),
                                                                                                (p_org, null, 'Autres dépenses d''exploitation',           'OUTFLOW', 'OPERATING',  true, false, false, v_now, v_now);
        get diagnostics v_rows = row_count;
        v_count := v_count + v_rows;
    end if;

    -- Payroll contributions (desktop V004): CLEISS rates at 01/01/2023, not checked on an official Congolese text
    -- (verified = false). TUS and CAMU disabled by default, as in the Excel edition.
    if not exists (select 1 from payroll_contribution where organisation_id = p_org) then
        insert into payroll_contribution (organisation_id, code, name, contribution_group, payer, rate_bp,
                                          monthly_ceiling, monthly_floor, enabled, effective_from, legal_source,
                                          verified, created_at, updated_at) values
                                                                                (p_org, 'CNSS_PENSION_EMPLOYEE', 'CNSS — Pension vieillesse (part salariale)', 'CNSS', 'EMPLOYEE', 400, 1200000, null, true,
                                                                                 date '2023-01-01', 'CLEISS, taux au 1er janvier 2023 ; repris par PwC Tax Summaries (revu le 10/12/2025). À confirmer auprès de la CNSS.', false, v_now, v_now),
                                                                                (p_org, 'CNSS_PENSION_EMPLOYER', 'CNSS — Pension vieillesse (part patronale)', 'CNSS', 'EMPLOYER', 800, 1200000, null, true,
                                                                                 date '2023-01-01', 'CLEISS, taux au 1er janvier 2023. À confirmer auprès de la CNSS.', false, v_now, v_now),
                                                                                (p_org, 'CNSS_FAMILY', 'CNSS — Prestations familiales', 'CNSS', 'EMPLOYER', 1003, 600000, null, true,
                                                                                 date '2023-01-01', 'CLEISS, taux au 1er janvier 2023. À confirmer auprès de la CNSS.', false, v_now, v_now),
                                                                                (p_org, 'CNSS_WORK_ACCIDENT', 'CNSS — Accidents du travail', 'CNSS', 'EMPLOYER', 225, 600000, null, true,
                                                                                 date '2023-01-01', 'CLEISS, taux au 1er janvier 2023. À confirmer auprès de la CNSS.', false, v_now, v_now),
                                                                                (p_org, 'TUS', 'Taxe unique sur les salaires (TUS)', 'PAYROLL_TAX', 'EMPLOYER', 750, null, null, false,
                                                                                 date '2025-01-01', 'PwC Tax Summaries (revu le 10/12/2025) : 7,5 % du salaire brut. La LF 2026 (art. 23) modifie seulement sa répartition. À confirmer auprès de la DGID.', false, v_now, v_now),
                                                                                (p_org, 'CAMU_HEALTH_EMPLOYEE', 'CAMU — Assurance maladie (part salariale)', 'CAMU', 'EMPLOYEE', 227, 600000, null, false,
                                                                                 date '2023-01-01', 'Loi de finances 2023 (JO édition spéciale n° 6-2023), article neuvième : 2,27 % salarié ; plafond CLEISS. Mise en œuvre à confirmer.', false, v_now, v_now),
                                                                                (p_org, 'CAMU_HEALTH_EMPLOYER', 'CAMU — Assurance maladie (part patronale)', 'CAMU', 'EMPLOYER', 455, 600000, null, false,
                                                                                 date '2023-01-01', 'Loi de finances 2023 (JO édition spéciale n° 6-2023), article neuvième : 4,55 % employeur ; plafond CLEISS. Mise en œuvre à confirmer.', false, v_now, v_now);
        get diagnostics v_rows = row_count;
        v_count := v_count + v_rows;
    end if;

    -- ITS scale per part (loi n° 42-2025, LF 2026, CGI art. 116 G, 1): official text checked (desktop ADR-002 #9)
    if not exists (select 1 from its_band where organisation_id = p_org) then
        insert into its_band (organisation_id, effective_from, up_to, rate_bp, fixed_amount, created_at, updated_at) values
                                                                                                                         (p_org, date '2026-01-01',  615000, null, 1200, v_now, v_now),
                                                                                                                         (p_org, date '2026-01-01', 1500000, 1000, null, v_now, v_now),
                                                                                                                         (p_org, date '2026-01-01', 3500000, 1500, null, v_now, v_now),
                                                                                                                         (p_org, date '2026-01-01', 5000000, 2000, null, v_now, v_now),
                                                                                                                         (p_org, date '2026-01-01',    null, 3000, null, v_now, v_now);
        get diagnostics v_rows = row_count;
        v_count := v_count + v_rows;
    end if;

    -- Simple settings: same keys and values as the desktop app_setting rows (V004, V007, V008, V009).
    -- No allocation rule is imposed (desktop V004). The default repair threshold stays empty.
    insert into organisation_setting (organisation_id, setting_key, value, updated_at) values
                                                                                           (p_org, 'fleet.repairWarningBp',      '8000',  v_now),
                                                                                           (p_org, 'fleet.documentAlertDays',    '30',    v_now),
                                                                                           (p_org, 'fleet.maintenanceAlertDays', '15',    v_now),
                                                                                           (p_org, 'fleet.maintenanceAlertKm',   '500',   v_now),
                                                                                           (p_org, 'loan.alertDays',             '7',     v_now),
                                                                                           (p_org, 'its.enabled',                'false', v_now),
                                                                                           (p_org, 'its.abatementBp',            '2000',  v_now),
                                                                                           (p_org, 'its.minimumTax',             '1200',  v_now),
                                                                                           (p_org, 'its.legalSource',            'CGI art. 116 et 116 A à 116 G — loi n° 42-2025 du 31/12/2025 (loi de finances 2026), Journal officiel édition spéciale n° 3-2026 du 05/01/2026.', v_now),
                                                                                           (p_org, 'payroll.recoverAdvances',    'true',  v_now),
                                                                                           (p_org, 'payroll.recoverShortages',   'true',  v_now),
                                                                                           (p_org, 'payroll.recoverOtherDebts',  'true',  v_now),
                                                                                           (p_org, 'payroll.debtCapBp',          '10000', v_now),
                                                                                           (p_org, 'fleet.restDays',             '7',     v_now),
                                                                                           (p_org, 'collection.objectiveBp',     '9500',  v_now),
                                                                                           (p_org, 'collection.redThresholdBp',  '5000',  v_now),
                                                                                           (p_org, 'closing.frequency',          'DAY',   v_now)
    on conflict (organisation_id, setting_key) do nothing;
    get diagnostics v_rows = row_count;
    v_count := v_count + v_rows;

    return v_count;
end;
$$;

do
$$
    begin
        perform fms_seed_organisation_settings(id) from organization;
    end;
$$;
