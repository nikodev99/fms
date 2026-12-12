-- Safety nets of V11 (employees, funds), checked by hand on PostgreSQL 16 (psql -f): every statement wrapped in
-- expect_fail must be refused by the database. Runs in one transaction rolled back at the end; needs organisation 1
-- with its delivered categories and accounts (V5, V8).
\set ON_ERROR_STOP 1
begin;
-- fixtures
update financial_account set opening_date = '2026-11-01', opening_balance = 5000000 where id = 1;
insert into driver (organisation_id, last_name, first_name, phone, status, pay_scheme, fixed_salary, created_at, updated_at)
values (1, 'MOUKALA', 'Jean', '06', 'ACTIVE', 'FIXED', 100000, now(), now());
insert into allocation_rule (organisation_id, name, purpose, basis, method, rate_bp, created_at, updated_at)
values (1, 'Entretien', 'MAINTENANCE', 'COLLECTIONS_PERCENT', 'x', 1500, now(), now());
insert into app_user (email, full_name, password_hash, email_verified_at, password_changed_at)
values ('ines@exemple.cg', 'Ines', 'x', now(), now());
create temp table ids as select (select max(id) from driver) d, (select max(id) from allocation_rule) r,
                                (select max(id) from app_user) u,
                                (select id from transaction_category where organisation_id=1 and code='NET_SALARY') c_sal,
                                (select min(id) from transaction_category where organisation_id=1 and direction='OUTFLOW' and nature='OPERATING' and not system) c_op;

create function expect_fail(p_sql text, p_label text) returns void language plpgsql as $$
begin
    begin
        execute p_sql;
    exception when others then
        raise notice 'OK refused: % (%)', p_label, sqlerrm;
        return;
    end;
    raise exception 'NOT REFUSED: %', p_label;
end $$;

-- employee
insert into employee (organisation_id, last_name, job_title, user_id, hire_date, status, monthly_salary, cnss_subject,
                      its_subject, created_at, updated_at)
select 1, 'NGOMA', 'Comptable', u, '2026-11-01', 'ACTIVE', 400000, true, true, now(), now() from ids;
select expect_fail($q$insert into employee (organisation_id, last_name, job_title, user_id, hire_date, status, monthly_salary,
  cnss_subject, its_subject, created_at, updated_at)
  select 1, 'BIS', 'Caissier', u, '2026-11-01', 'ACTIVE', 1, false, false, now(), now() from ids$q$, 'one employee record per member');
select expect_fail($q$update employee set monthly_salary = 0$q$, 'salary is positive');
select expect_fail($q$update employee set end_date = '2026-10-31'$q$, 'leaves after hire');
select expect_fail($q$update employee set cnss_subject = false, cnss_number = '123'$q$, 'CNSS number only when subject');
select expect_fail($q$update employee set dependent_children = 21$q$, 'children range');
select expect_fail($q$delete from employee$q$, 'employee deleted');

-- payslip: one payee, an employee is paid a fixed salary
create temp table e as select max(id) id from employee;
select expect_fail($q$insert into payslip (organisation_id, period, driver_id, employee_id, pay_scheme, collections_base, fixed_part, commission, adjustment,
  gross, employee_contributions, its, its_parts_tenths, net_before_recoveries, advance_recovered, shortage_recovered,
  other_debt_recovered, net_payable, employer_charges, employer_cost, status, created_at, updated_at)
  select 1, '2026-11-01', d, (select id from e), 'FIXED', 0, 400000, 0, 0, 400000, 0, 0, 10, 400000, 0, 0, 0, 400000, 0, 400000,
  'DRAFT', now(), now() from ids$q$, 'driver and employee on one payslip');
select expect_fail($q$insert into payslip (organisation_id, period, pay_scheme, collections_base, fixed_part, commission, adjustment,
  gross, employee_contributions, its, its_parts_tenths, net_before_recoveries, advance_recovered, shortage_recovered,
  other_debt_recovered, net_payable, employer_charges, employer_cost, status, created_at, updated_at)
  values (1, '2026-11-01', 'FIXED', 0, 400000, 0, 0, 400000, 0, 0, 10, 400000, 0, 0, 0, 400000, 0, 400000,
  'DRAFT', now(), now())$q$, 'payslip without payee');
select expect_fail($q$insert into payslip (organisation_id, period, employee_id, pay_scheme, collections_base, fixed_part, commission, adjustment,
  gross, employee_contributions, its, its_parts_tenths, net_before_recoveries, advance_recovered, shortage_recovered,
  other_debt_recovered, net_payable, employer_charges, employer_cost, status, created_at, updated_at)
  select 1, '2026-11-01', id, 'PERCENTAGE', 100000, 0, 10000, 0, 10000, 0, 0, 10, 10000, 0, 0, 0, 10000, 0, 10000,
  'DRAFT', now(), now() from e$q$, 'employee on commission');
insert into payslip (organisation_id, period, employee_id, pay_scheme, collections_base, fixed_part, commission, adjustment,
                     gross, employee_contributions, its, its_parts_tenths, net_before_recoveries, advance_recovered, shortage_recovered,
                     other_debt_recovered, net_payable, employer_charges, employer_cost, status, created_at, updated_at)
select 1, '2026-11-01', id, 'FIXED', 0, 400000, 0, 0, 400000, 16000, 35575, 10, 348425, 0, 0, 0, 348425, 81120, 481120,
       'DRAFT', now(), now() from e;
select expect_fail($q$insert into payslip (organisation_id, period, employee_id, pay_scheme, collections_base, fixed_part, commission, adjustment,
  gross, employee_contributions, its, its_parts_tenths, net_before_recoveries, advance_recovered, shortage_recovered,
  other_debt_recovered, net_payable, employer_charges, employer_cost, status, created_at, updated_at)
  select 1, '2026-11-01', id, 'FIXED', 0, 400000, 0, 0, 400000, 16000, 35575, 10, 348425, 0, 0, 0, 348425, 81120, 481120,
  'DRAFT', now(), now() from e$q$, 'second payslip of the month for an employee');
select expect_fail($q$update payslip set employee_id = null, driver_id = (select d from ids) where employee_id is not null$q$,
                   'payslip keeps its payee');

-- funds
insert into fund (organisation_id, kind, name, created_at, updated_at) values (1, 'PAYROLL', 'Salaires', now(), now());
insert into fund (organisation_id, kind, name, allocation_rule_id, created_at, updated_at)
select 1, 'PROVISION', 'Entretien', r, now(), now() from ids;
create temp table f as select (select id from fund where kind = 'PAYROLL' and organisation_id = 1) pay,
                              (select id from fund where kind = 'PROVISION' and organisation_id = 1) prov;
select expect_fail($q$insert into fund (organisation_id, kind, name, created_at, updated_at)
  values (1, 'PAYROLL', 'Salaires 2', now(), now())$q$, 'one payroll fund');
select expect_fail($q$insert into fund (organisation_id, kind, name, allocation_rule_id, created_at, updated_at)
  select 1, 'PROVISION', 'Bis', r, now(), now() from ids$q$, 'one fund per rule');
select expect_fail($q$insert into fund (organisation_id, kind, name, created_at, updated_at)
  values (1, 'PROVISION', 'Sans règle', now(), now())$q$, 'provision fund without rule');
select expect_fail($q$insert into fund (organisation_id, kind, name, created_at, updated_at)
  values (1, 'LOAN', 'Sans prêt', now(), now())$q$, 'loan fund without loan');
select expect_fail($q$update fund set kind = 'PROVISION' where kind = 'PAYROLL'$q$, 'fund keeps its nature');
select expect_fail($q$delete from fund$q$, 'fund deleted');
update fund set name = 'Entretien véhicules', active = false where kind = 'PROVISION';

-- allocations
insert into fund_allocation (organisation_id, allocation_date, kind, first_of_day, collections, created_by, created_at)
values (1, '2026-12-01', 'DAY', true, 35000, 'owner', now());
select expect_fail($q$insert into fund_allocation (organisation_id, allocation_date, kind, first_of_day, collections, created_by, created_at)
  values (1, '2026-12-01', 'DAY', true, 1, 'owner', now())$q$, 'fixed shares once a day');
insert into fund_allocation (organisation_id, allocation_date, kind, first_of_day, collections, created_by, created_at)
values (1, '2026-12-01', 'DAY', false, 5000, 'owner', now());
select expect_fail($q$insert into fund_allocation (organisation_id, allocation_date, kind, first_of_day, collections, created_by, created_at)
  values (1, '2026-12-01', 'KM', false, 0, 'owner', now())$q$, 'mileage share without vehicle nor km');
select expect_fail($q$update fund_allocation set collections = 1$q$, 'allocation frozen');
select expect_fail($q$delete from fund_allocation$q$, 'allocation deleted');

-- entries
create temp table a as select min(id) id from fund_allocation where organisation_id = 1 and allocation_date = '2026-12-01';
insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, allocation_id, basis, label, created_by, created_at)
select 1, prov, '2026-12-01', 'ALLOCATION', 5250, (select id from a), 'fund.basis.collections', 'Point', 'owner', now() from f;
select expect_fail($q$insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, allocation_id, label, created_by, created_at)
  select 1, prov, '2026-12-01', 'ALLOCATION', -5, (select id from a), 'x', 'owner', now() from f$q$, 'allocation is positive');
select expect_fail($q$insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, label, created_by, created_at)
  select 1, prov, '2026-12-01', 'ALLOCATION', 5, 'x', 'owner', now() from f$q$, 'allocation without share-out');
insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, user_name, created_at, updated_at)
select 1, '2026-12-01', now(), 'OUTFLOW', c_op, 'OPERATING', 1, 3000, 'MANUAL', 'x', now(), now() from ids;
create temp table t as select max(id) id from financial_transaction where organisation_id = 1;
insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, transaction_id, label, created_by, created_at)
select 1, prov, '2026-12-01', 'SPENDING', -3000, (select id from t), 'Vidange', 'owner', now() from f;
select expect_fail($q$insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, transaction_id, label, created_by, created_at)
  select 1, pay, '2026-12-01', 'SPENDING', -3000, (select id from t), 'x', 'owner', now() from f$q$, 'outflow paid by two funds');
select expect_fail($q$insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, transaction_id, label, created_by, created_at)
  select 1, pay, '2026-12-01', 'SPENDING', 3000, (select id from t), 'x', 'owner', now() from f$q$, 'spending is negative');
insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, transaction_id, reversal_of_id, label, created_by, created_at)
select 1, prov, '2026-12-02', 'REVERSAL', 3000, (select id from t),
       (select max(id) from fund_entry where kind = 'SPENDING'), 'Annulation', 'owner', now() from f;
select expect_fail($q$insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, transaction_id, reversal_of_id, label, created_by, created_at)
  select 1, prov, '2026-12-02', 'REVERSAL', 3000, (select id from t),
  (select max(id) from fund_entry where kind = 'SPENDING'), 'x', 'owner', now() from f$q$, 'given back twice');
insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, peer_fund_id, label, created_by, created_at)
select 1, pay, '2026-12-02', 'TRANSFER', 10000, null, 'Dotation initiale', 'owner', now() from f;
select expect_fail($q$insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, peer_fund_id, label, created_by, created_at)
  select 1, pay, '2026-12-02', 'TRANSFER', 10, pay, 'x', 'owner', now() from f$q$, 'transfer to itself');
select expect_fail($q$insert into fund_entry (organisation_id, fund_id, entry_date, kind, amount, peer_fund_id, label, created_by, created_at)
  select 1, pay, '2026-12-02', 'TRANSFER', 0, null, 'x', 'owner', now() from f$q$, 'empty transfer');
select expect_fail($q$update fund_entry set amount = 1$q$, 'entry frozen');
select expect_fail($q$delete from fund_entry$q$, 'entry deleted');

-- category linked to a fund of another organisation
insert into organisation (name, country, currency, time_zone, created_at, updated_at)
values ('Autre', 'CG', 'XAF', 'Africa/Brazzaville', now(), now());
insert into fund (organisation_id, kind, name, created_at, updated_at)
select max(id), 'PAYROLL', 'Salaires', now(), now() from organisation;
select expect_fail($q$update transaction_category set fund_id = (select max(id) from fund) where id = (select c_op from ids)$q$,
                   'fund of another organisation');
update transaction_category set fund_id = (select prov from f) where id = (select c_op from ids);

rollback;
