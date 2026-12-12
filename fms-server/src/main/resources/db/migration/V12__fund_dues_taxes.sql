-- V12 — Envelopes "to the point" (ADR SaaS-010): the Taxes envelope, what each envelope is owed (dues) apart from
-- what it really received, the regularisation of a validated payslip (withholdings to Taxes, gaps kept as an
-- information register) and the company's own taxes.

-- 1. Taxes envelope: one per organisation, no link.
alter table fund drop constraint fund_kind;
alter table fund add constraint fund_kind check (kind in ('PROVISION', 'PAYROLL', 'LOAN', 'TAX'));
create unique index fund_tax_uq on fund (organisation_id) where kind = 'TAX';

-- 2. What an envelope is owed. SHARE: a part of a day (fixed salary, its charges, company tax, instalment, fixed
-- provision; a commission and its charges; a provision in % of a batch; km). WITHHOLDING: withholdings of a payslip
-- moved from Salaries (−) to Taxes (+). REGULARISATION: payslip real − estimate (±). Money is given to an envelope
-- only from collections, never more than received: what is owed and not received yet is carried to the next ones.
create table fund_due (
                          id                  bigint generated always as identity primary key,
                          organisation_id     bigint        not null references organization (id),
                          fund_id             bigint        not null,
                          due_date            date          not null,
                          kind                varchar(14)   not null,
                          amount              bigint        not null,
                          basis               varchar(40)   not null,
                          allocation_id       bigint,
                          payslip_id          bigint,
                          driver_id           bigint,
                          employee_id         bigint,
                          label               varchar(200),
                          created_by          varchar(100)  not null,
                          created_at          timestamptz   not null,
                          constraint fund_due_org_id_uq unique (organisation_id, id),
                          constraint fund_due_fund_fk foreign key (organisation_id, fund_id) references fund (organisation_id, id),
                          constraint fund_due_allocation_fk foreign key (organisation_id, allocation_id)
                              references fund_allocation (organisation_id, id),
                          constraint fund_due_payslip_fk foreign key (organisation_id, payslip_id) references payslip (organisation_id, id),
                          constraint fund_due_driver_fk foreign key (organisation_id, driver_id) references driver (organisation_id, id),
                          constraint fund_due_employee_fk foreign key (organisation_id, employee_id) references employee (organisation_id, id),
                          constraint fund_due_kind check (kind in ('SHARE', 'WITHHOLDING', 'REGULARISATION')),
                          constraint fund_due_shape check (
                              (kind = 'SHARE' and amount > 0 and allocation_id is not null and payslip_id is null)
                                  or (kind in ('WITHHOLDING', 'REGULARISATION') and amount <> 0 and payslip_id is not null
                                  and allocation_id is null)),
                          constraint fund_due_payee check (driver_id is null or employee_id is null)
);

create index fund_due_fund_idx on fund_due (organisation_id, fund_id, due_date);
create index fund_due_payslip_idx on fund_due (organisation_id, payslip_id) where payslip_id is not null;
create index fund_due_driver_idx on fund_due (organisation_id, driver_id, due_date) where driver_id is not null;
create index fund_due_employee_idx on fund_due (organisation_id, employee_id, due_date) where employee_id is not null;

create trigger fund_due_frozen
    before update or delete on fund_due
    for each row execute function fms_forbid_change();

-- 3. Movements of a payslip's regularisation: WITHHOLDING (± between Salaries and Taxes), RELEASE (surplus given
-- back to the owner, −; taken back +, if the payslip is cancelled).
alter table fund_entry add column payslip_id bigint;
alter table fund_entry add constraint fund_entry_payslip_fk foreign key (organisation_id, payslip_id)
    references payslip (organisation_id, id);
alter table fund_entry drop constraint fund_entry_kind;
alter table fund_entry add constraint fund_entry_kind
    check (kind in ('ALLOCATION', 'SPENDING', 'REVERSAL', 'TRANSFER', 'WITHHOLDING', 'RELEASE'));
alter table fund_entry drop constraint fund_entry_shape;
alter table fund_entry add constraint fund_entry_shape check (
    (kind = 'ALLOCATION' and amount > 0 and allocation_id is not null and transaction_id is null
        and peer_fund_id is null and payslip_id is null)
        or (kind = 'SPENDING' and amount < 0 and transaction_id is not null and allocation_id is null
        and peer_fund_id is null and payslip_id is null)
        or (kind = 'REVERSAL' and amount > 0 and transaction_id is not null and reversal_of_id is not null
        and payslip_id is null)
        or (kind = 'TRANSFER' and amount <> 0 and transaction_id is null and allocation_id is null
        and peer_fund_id is distinct from fund_id and payslip_id is null)
        or (kind in ('WITHHOLDING', 'RELEASE') and amount <> 0 and payslip_id is not null and transaction_id is null
        and allocation_id is null));

-- 4. Gaps register (decision of 12/12/2026: information only). The money of a surplus goes back to the owner, a
-- deficit is owed again; the treasury is never touched. A cancelled payslip adds the opposite row.
create table fund_regularisation (
                                     id                  bigint generated always as identity primary key,
                                     organisation_id     bigint        not null references organization (id),
                                     payslip_id          bigint        not null,
                                     fund_id             bigint        not null,
                                     period              date          not null,
                                     estimated           bigint        not null,
                                     actual              bigint        not null,
                                     gap                 bigint        not null,
                                     withheld            bigint        not null default 0,
                                     reversal_of_id      bigint,
                                     created_by          varchar(100)  not null,
                                     created_at          timestamptz   not null,
                                     constraint fund_regularisation_org_id_uq unique (organisation_id, id),
                                     constraint fund_regularisation_payslip_fk foreign key (organisation_id, payslip_id)
                                         references payslip (organisation_id, id),
                                     constraint fund_regularisation_fund_fk foreign key (organisation_id, fund_id) references fund (organisation_id, id),
                                     constraint fund_regularisation_reversal_fk foreign key (organisation_id, reversal_of_id)
                                         references fund_regularisation (organisation_id, id),
                                     constraint fund_regularisation_gap check (
                                         (reversal_of_id is null and gap = actual - estimated)
                                             or (reversal_of_id is not null and gap = actual - estimated))
);

create unique index fund_regularisation_uq on fund_regularisation (organisation_id, payslip_id, fund_id)
    where reversal_of_id is null;
create unique index fund_regularisation_reversal_uq on fund_regularisation (organisation_id, reversal_of_id)
    where reversal_of_id is not null;

create trigger fund_regularisation_frozen
    before update or delete on fund_regularisation
    for each row execute function fms_forbid_change();

-- 5. The company's own taxes (amounts typed by the owner: no rate is invented).
create table company_tax (
                             id                  bigint generated always as identity primary key,
                             organisation_id     bigint        not null references organization (id),
                             version             bigint        not null default 0,
                             name                varchar(80)   not null,
                             amount              bigint        not null,
                             periodicity         varchar(10)   not null,
                             active              boolean       not null default true,
                             notes               varchar(500),
                             created_at          timestamptz   not null,
                             updated_at          timestamptz   not null,
                             constraint company_tax_org_id_uq unique (organisation_id, id),
                             constraint company_tax_amount check (amount > 0),
                             constraint company_tax_periodicity check (periodicity in ('MONTHLY', 'QUARTERLY', 'YEARLY'))
);

create unique index company_tax_name_uq on company_tax (organisation_id, lower(name));

-- 6. Salaries, their charges, taxes and loans are now computed (envelopes Salaries, Taxes and of each loan): the
-- provision rules made for them would count them twice. Kept for history, deactivated.
update allocation_rule set active = false, version = version + 1, updated_at = now()
where active and purpose in ('DRIVER_PAY', 'PAYROLL_CHARGES', 'TAXES', 'LOAN_REPAYMENT');
update fund set active = false, version = version + 1, updated_at = now()
where active and kind = 'PROVISION' and allocation_rule_id in (select id from allocation_rule
                                                               where purpose in ('DRIVER_PAY', 'PAYROLL_CHARGES', 'TAXES', 'LOAN_REPAYMENT', 'OWNER_INCOME'));
