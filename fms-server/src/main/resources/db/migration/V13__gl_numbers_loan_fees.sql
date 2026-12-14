-- V13 — GL numbers and loan fees withheld at disbursement (ADR SaaS-011).
-- Never edit this file once delivered: add a new migration.

-- 1. GL number: 5 digits inspired by the SYSCOHADA revised chart of accounts (management reference, not an accounting
-- entry). Salaries 42200 (422 Personnel, rémunérations dues), Taxes 44000 (44 État), loans 162xx (162 Emprunts et
-- dettes auprès des établissements de crédit), provisions 198xx (198 Autres provisions pour risques et charges). The
-- owner's GL is not a row: 10400 (104 Compte de l'exploitant), reserved.
alter table fund add column number varchar(5);

update fund set number = '42200' where kind = 'PAYROLL';
update fund set number = '44000' where kind = 'TAX';
with numbered as (
    select id, kind, row_number() over (partition by organisation_id, kind order by id) as rank
    from fund
    where kind in ('LOAN', 'PROVISION')
)
update fund f
set number = case n.kind when 'LOAN' then '162' else '198' end || lpad(n.rank::text, 2, '0')
from numbered n
where f.id = n.id;

alter table fund alter column number set not null;
alter table fund add constraint fund_number_format check (number ~ '^[0-9]{5}$');
alter table fund add constraint fund_number_owner check (number not like '104%');
alter table fund add constraint fund_number_uq unique (organisation_id, number);

-- A fund keeps its nature, its link and its number; only its name (kept in step with its rule or loan) and its state
-- move.
create or replace function fms_fund_identity() returns trigger
    language plpgsql as
$$
begin
    if new.organisation_id <> old.organisation_id or new.kind <> old.kind
        or new.allocation_rule_id is distinct from old.allocation_rule_id
        or new.loan_id is distinct from old.loan_id
        or new.number <> old.number then
        raise exception 'FMS: a fund keeps its nature' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

-- 2. A system category stays locked, except its GL (the fund that pays it by default). V5's trigger refused every
-- change, the GL included: the link could not be set on "Entretien et réparations", "Assurance emprunteur"…
create or replace function fms_forbid_system_category_change() returns trigger
    language plpgsql as
$$
begin
    if old.system then
        if tg_op = 'UPDATE'
            and new.organisation_id = old.organisation_id
            and new.code is not distinct from old.code
            and new.name = old.name
            and new.direction = old.direction
            and new.nature = old.nature
            and new.direct_entry = old.direct_entry
            and new.requires_vehicle = old.requires_vehicle
            and new.system = old.system
            and new.active = old.active then
            return new;
        end if;
        raise exception 'FMS: system transaction category % cannot be changed or deleted', old.code
            using errcode = 'P0001';
    end if;
    return case when tg_op = 'DELETE' then old else new end;
end;
$$;

-- 3. Fees and insurance withheld by the bank at disbursement: the account receives principal − fees; the instalments
-- are computed on the principal and never carry these fees again. Posted once, as an outflow of the disbursement.
alter table loan add column upfront_fees bigint not null default 0;
alter table loan add column fees_transaction_id bigint;
alter table loan add constraint loan_upfront_fees check (upfront_fees >= 0 and upfront_fees < principal);
alter table loan add constraint loan_fees_transaction_fk foreign key (organisation_id, fees_transaction_id)
    references financial_transaction (organisation_id, id);
alter table loan add constraint loan_fees_tx check (fees_transaction_id is null
    or (disbursement_transaction_id is not null and upfront_fees > 0));

-- V9's check of the ledger entries, the disbursement now made of two entries: the inflow of the principal and the
-- outflow of the fees withheld (source LOAN_DISBURSEMENT both).
create or replace function fms_payroll_loan_entry_checks() returns trigger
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
        if not found or v_loan.status <> 'ACTIVE'
            or (new.direction = 'INFLOW' and new.amount <> v_loan.principal)
            or (new.direction = 'OUTFLOW' and new.amount <> v_loan.upfront_fees) then
            raise exception 'FMS: a disbursement is the principal of an active loan, its outflow the fees withheld'
                using errcode = 'P0001';
        end if;
    end if;
    return new;
end;
$$;

-- System category of these fees (SystemCategory.LOAN_FEES), for the existing and the new organisations.
create function fms_seed_organisation_loan_fees(p_org bigint) returns integer
    language plpgsql as
$$
declare
    v_name varchar(60) := 'Frais et assurance retenus au déblocage';
    v_rows integer;
begin
    if exists (select 1 from transaction_category where organisation_id = p_org and code = 'LOAN_FEES') then
        return 0;
    end if;
    if exists (select 1 from transaction_category where organisation_id = p_org and lower(name) = lower(v_name)) then
        v_name := 'Frais d''emprunt retenus au déblocage';
    end if;
    insert into transaction_category (organisation_id, code, name, direction, nature, direct_entry, requires_vehicle,
                                      system, created_at, updated_at)
    values (p_org, 'LOAN_FEES', v_name, 'OUTFLOW', 'FINANCIAL_CHARGE', false, false, true, now(), now());
    get diagnostics v_rows = row_count;
    return v_rows;
end;
$$;

select fms_seed_organisation_loan_fees(id) from organization;
