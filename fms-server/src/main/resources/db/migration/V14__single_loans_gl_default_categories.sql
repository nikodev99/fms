-- V14 — One "Emprunts" GL for every loan, each loan keeping its own dues and receipts; default GL of the categories
-- (ADR SaaS-012). Never edit this file once delivered: add a new migration.

-- 1. The loan a due, a movement belongs to, inside the Emprunts GL (the vehicle rule applies loan by loan).
alter table fund_due add column loan_id bigint;
alter table fund_due add constraint fund_due_loan_fk foreign key (organisation_id, loan_id)
    references loan (organisation_id, id);
alter table fund_entry add column loan_id bigint;
alter table fund_entry add constraint fund_entry_loan_fk foreign key (organisation_id, loan_id)
    references loan (organisation_id, id);
create index fund_due_loan_idx on fund_due (organisation_id, loan_id) where loan_id is not null;
create index fund_entry_loan_idx on fund_entry (organisation_id, loan_id) where loan_id is not null;

-- A transfer between two former loan GLs is now a move inside the Emprunts GL, from one loan to another.
alter table fund_entry drop constraint fund_entry_shape;
alter table fund_entry add constraint fund_entry_shape check (
    (kind = 'ALLOCATION' and amount > 0 and allocation_id is not null and transaction_id is null
        and peer_fund_id is null and payslip_id is null)
        or (kind = 'SPENDING' and amount < 0 and transaction_id is not null and allocation_id is null
        and peer_fund_id is null and payslip_id is null)
        or (kind = 'REVERSAL' and amount > 0 and transaction_id is not null and reversal_of_id is not null
        and payslip_id is null)
        or (kind = 'TRANSFER' and amount <> 0 and transaction_id is null and allocation_id is null
        and (peer_fund_id is distinct from fund_id or loan_id is not null) and payslip_id is null)
        or (kind in ('WITHHOLDING', 'RELEASE') and amount <> 0 and payslip_id is not null and transaction_id is null
        and allocation_id is null));

-- 2. Merge the GLs of the loans (one per loan until V13) into the oldest one, per organisation. Nothing is lost: every
-- due and movement keeps its amount, date and label, re-labelled to the Emprunts GL with the loan it belonged to.
-- The frozen tables are opened for this rewrite only.
alter table fund_due disable trigger fund_due_frozen;
alter table fund_entry disable trigger fund_entry_frozen;
alter table fund disable trigger fund_identity;
alter table fund disable trigger fund_no_delete;

create temp table v14_loan_fund as
select f.id as fund_id, f.organisation_id, f.loan_id,
       min(f.id) over (partition by f.organisation_id) as keeper_id
from fund f
where f.kind = 'LOAN';

update fund_due d set loan_id = m.loan_id
from v14_loan_fund m where d.fund_id = m.fund_id;
update fund_entry e set loan_id = m.loan_id
from v14_loan_fund m where e.fund_id = m.fund_id;

update fund_due d set fund_id = m.keeper_id
from v14_loan_fund m where d.fund_id = m.fund_id and m.fund_id <> m.keeper_id;
update fund_entry e set fund_id = m.keeper_id
from v14_loan_fund m where e.fund_id = m.fund_id and m.fund_id <> m.keeper_id;
update fund_entry e set peer_fund_id = m.keeper_id
from v14_loan_fund m where e.peer_fund_id = m.fund_id and m.fund_id <> m.keeper_id;
update transaction_category c set fund_id = m.keeper_id
from v14_loan_fund m where c.fund_id = m.fund_id and m.fund_id <> m.keeper_id;

delete from fund f using v14_loan_fund m where f.id = m.fund_id and m.fund_id <> m.keeper_id;
drop table v14_loan_fund;

alter table fund drop constraint fund_links;
drop index fund_loan_uq;
alter table fund drop constraint fund_loan_fk;
update fund set loan_id = null, number = '16200', name = 'Emprunts', active = true, updated_at = now()
where kind = 'LOAN';
alter table fund drop column loan_id;
alter table fund add constraint fund_links check ((kind = 'PROVISION') = (allocation_rule_id is not null));
create unique index fund_loans_uq on fund (organisation_id) where kind = 'LOAN';

alter table fund_due enable trigger fund_due_frozen;
alter table fund_entry enable trigger fund_entry_frozen;
alter table fund enable trigger fund_identity;
alter table fund enable trigger fund_no_delete;

-- A fund keeps its nature, its rule and its number (the loan link is gone).
create or replace function fms_fund_identity() returns trigger
    language plpgsql as
$$
begin
    if new.organisation_id <> old.organisation_id or new.kind <> old.kind
        or new.allocation_rule_id is distinct from old.allocation_rule_id
        or new.number <> old.number then
        raise exception 'FMS: a fund keeps its nature' using errcode = 'P0001';
    end if;
    return new;
end;
$$;

-- 3. Default GL of the categories, where none is chosen yet (owner's otherwise): salaries and advances to Salaires,
-- payroll charges and taxes to Taxes, instalments (principal, interest, insurance) to Emprunts. The fees withheld at
-- a disbursement stay the owner's: they are paid from the loan received, never owed to the Emprunts GL.
update transaction_category c set fund_id = f.id, version = c.version + 1, updated_at = now()
from fund f
where f.organisation_id = c.organisation_id and c.fund_id is null and c.direction = 'OUTFLOW'
  and ((f.kind = 'PAYROLL' and (c.code in ('NET_SALARY', 'SALARY_ADVANCE')
    or (c.code is null and c.name = 'Salaires des mois antérieurs au démarrage')))
    or (f.kind = 'TAX' and c.code is null and c.name in ('Charges sociales et ITS versés', 'Impôts et taxes'))
    or (f.kind = 'LOAN' and c.code in ('LOAN_PRINCIPAL', 'LOAN_INTEREST', 'LOAN_INSURANCE')));
