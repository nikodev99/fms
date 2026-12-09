-- Safety nets of V9 (payroll and loans), checked by hand on PostgreSQL 16 (psql -f): every statement wrapped in
-- expect_fail must be refused by the database. Runs in one transaction rolled back at the end; needs organisation 1
-- with its delivered categories and accounts (V5, V8).
\set ON_ERROR_STOP 1
begin;
-- fixtures
insert into organisation_setting values (1, 'operations.startDate', '2026-11-01', 1, now())
on conflict (organisation_id, setting_key) do update set value = excluded.value;
update financial_account set opening_date = '2026-11-01', opening_balance = 5000000 where id = 1;
insert into driver (organisation_id, last_name, first_name, phone, status, pay_scheme, fixed_salary, created_at, updated_at)
values (1, 'MOUKALA', 'Jean', '06', 'ACTIVE', 'FIXED', 100000, now(), now());
create temp table ids as select (select max(id) from driver) d,
                                (select id from transaction_category where organisation_id=1 and code='NET_SALARY') c_sal,
                                (select id from transaction_category where organisation_id=1 and code='LOAN_DISBURSEMENT') c_dis,
                                (select id from transaction_category where organisation_id=1 and code='LOAN_PRINCIPAL') c_pri;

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

-- payslip: a draft, then the checks of its amounts
insert into payslip (organisation_id, period, driver_id, pay_scheme, collections_base, fixed_part, commission, adjustment,
                     gross, employee_contributions, its, its_parts_tenths, net_before_recoveries, advance_recovered, shortage_recovered,
                     other_debt_recovered, net_payable, employer_charges, employer_cost, status, created_at, updated_at)
select 1, '2026-11-01', d, 'FIXED', 0, 100000, 0, 0, 100000, 4000, 0, 10, 96000, 6000, 0, 0, 90000, 20000, 120000,
       'DRAFT', now(), now() from ids;
select expect_fail($q$insert into payslip (organisation_id, period, driver_id, pay_scheme, collections_base, fixed_part, commission, adjustment,
  gross, employee_contributions, its, its_parts_tenths, net_before_recoveries, advance_recovered, shortage_recovered,
  other_debt_recovered, net_payable, employer_charges, employer_cost, status, created_at, updated_at)
  select 1, '2026-11-01', d, 'FIXED', 0, 100000, 0, 0, 100000, 0, 0, 10, 100000, 0, 0, 0, 100000, 0, 100000,
  'DRAFT', now(), now() from ids$q$, 'second payslip of the month');
select expect_fail($q$update payslip set net_payable = 1$q$, 'net is net before recoveries minus recoveries');
select expect_fail($q$update payslip set employer_cost = 1$q$, 'employer cost is gross plus charges');
select expect_fail($q$update payslip set period = '2026-11-15'$q$, 'period is a first day');
select expect_fail($q$update payslip set adjustment = 500, gross = 100500, net_before_recoveries = 96500, net_payable = 90500, employer_cost = 120500$q$, 'adjustment without reason');
select expect_fail($q$update payslip set status = 'VALIDATED'$q$, 'validated without date');
select expect_fail($q$delete from payslip$q$, 'delete payslip');
insert into payslip_line (organisation_id, payslip_id, position, code, name, contribution_group, payer, base, rate_bp, amount)
select 1, max(id), 1, 'CNSS_PENSION_EMPLOYEE', 'CNSS', 'CNSS', 'EMPLOYEE', 100000, 400, 4000 from payslip;
select expect_fail($q$update payslip_line set amount = 1$q$, 'line never updated');
-- salary payment before validation refused
select expect_fail($q$insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, driver_id, source, source_id, user_name, created_at, updated_at)
  select 1, '2026-12-01', now(), 'OUTFLOW', c_sal, 'PAYROLL', 1, 90000, d, 'PAYROLL', (select max(id) from payslip), 'x', now(), now() from ids$q$, 'pay a draft');
update payslip set status = 'VALIDATED', validated_at = now(), validated_by = 'owner';
select expect_fail($q$insert into payslip_line (organisation_id, payslip_id, position, code, name, contribution_group, payer, base, rate_bp, amount)
  select 1, max(id), 2, 'X', 'X', 'OTHER', 'EMPLOYER', 1, 1, 1 from payslip$q$, 'line on a validated payslip');
select expect_fail($q$delete from payslip_line$q$, 'delete a line of a validated payslip');
select expect_fail($q$update payslip set gross = 1, fixed_part = 1$q$, 'validated amounts fixed');
select expect_fail($q$update payslip set status = 'DRAFT'$q$, 'back to draft');
select expect_fail($q$insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, driver_id, source, source_id, user_name, created_at, updated_at)
  select 1, '2026-12-01', now(), 'OUTFLOW', c_sal, 'PAYROLL', 1, 89999, d, 'PAYROLL', (select max(id) from payslip), 'x', now(), now() from ids$q$, 'pay another amount than the net');
insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, driver_id, source, source_id, user_name, created_at, updated_at)
select 1, '2026-12-01', now(), 'OUTFLOW', c_sal, 'PAYROLL', 1, 90000, d, 'PAYROLL', (select max(id) from payslip), 'x', now(), now() from ids;
select expect_fail($q$update payslip set status = 'PAID'$q$, 'paid without payment link');
update payslip set status = 'PAID', paid_date = '2026-12-01', account_id = 1,
                   transaction_id = (select max(id) from financial_transaction where source = 'PAYROLL');
select expect_fail($q$update payslip set status = 'CANCELLED', cancel_reason = 'x', paid_date = null, account_id = null, transaction_id = null$q$, 'cancel a paid payslip');

-- loan: disbursed on the cash account
insert into loan (organisation_id, lender, principal, annual_rate_bp, term_count, frequency, first_due_date,
                  disbursement_date, disbursement_account_id, status, created_at, updated_at)
values (1, 'BGFI', 3000000, 1200, 3, 'MONTHLY', '2026-12-05', '2026-11-20', 1, 'ACTIVE', now(), now());
select expect_fail($q$insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, source_id, user_name, created_at, updated_at)
  select 1, '2026-11-20', now(), 'INFLOW', c_dis, 'FINANCING', 1, 2999999, 'LOAN_DISBURSEMENT', (select max(id) from loan), 'x', now(), now() from ids$q$, 'disbursement is the principal');
insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, source_id, user_name, created_at, updated_at)
select 1, '2026-11-20', now(), 'INFLOW', c_dis, 'FINANCING', 1, 3000000, 'LOAN_DISBURSEMENT', (select max(id) from loan), 'x', now(), now() from ids;
update loan set disbursement_transaction_id = (select max(id) from financial_transaction where source = 'LOAN_DISBURSEMENT');
select expect_fail($q$update loan set disbursement_account_id = 2$q$, 'disbursement posted');
select expect_fail($q$update loan set disbursement_account_id = null, disbursement_date = '2026-11-20'$q$, 'account without date');
select expect_fail($q$delete from loan$q$, 'delete loan');
insert into loan_instalment (organisation_id, loan_id, seq, due_date, principal, interest, insurance, total, balance_after, status, created_at, updated_at)
select 1, max(id), s, ('2026-11-05'::date + (s || ' month')::interval)::date, 1000000, 10000, 0, 1010000, 3000000 - s * 1000000,
       'DUE', now(), now() from loan, generate_series(1, 3) s group by s;
select expect_fail($q$update loan_instalment set principal = 1 where seq = 1$q$, 'instalment amounts fixed');
select expect_fail($q$update loan_instalment set total = 1 where seq = 1$q$, 'total is the sum');
select expect_fail($q$insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, source_id, user_name, created_at, updated_at)
  select 1, '2026-12-05', now(), 'OUTFLOW', c_pri, 'FINANCING', 1, 1010001, 'LOAN', (select id from loan_instalment where seq = 1), 'x', now(), now() from ids$q$, 'more than the instalment');
insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, source_id, user_name, created_at, updated_at)
select 1, '2026-12-05', now(), 'OUTFLOW', c_pri, 'FINANCING', 1, 1000000, 'LOAN', (select id from loan_instalment where seq = 1), 'x', now(), now() from ids;
select expect_fail($q$update loan_instalment set status = 'PAID' where seq = 1$q$, 'paid without account');
update loan_instalment set status = 'PAID', paid_on = '2026-12-05', account_id = 1,
                           principal_tx_id = (select max(id) from financial_transaction where source = 'LOAN') where seq = 1;
select expect_fail($q$update loan_instalment set status = 'CANCELLED', paid_on = null, account_id = null, principal_tx_id = null where seq = 1$q$, 'paid instalment cancelled');
select expect_fail($q$delete from loan_instalment where seq = 3$q$, 'schedule fixed once paid');
select expect_fail($q$insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, source_id, user_name, created_at, updated_at)
  select 1, '2026-12-05', now(), 'OUTFLOW', c_pri, 'FINANCING', 1, 1000000, 'LOAN', (select id from loan_instalment where seq = 1), 'x', now(), now() from ids$q$, 'pay a paid instalment');
update loan set status = 'CANCELLED', cancel_reason = 'test';
select expect_fail($q$update loan set lender = 'Other'$q$, 'cancelled loan final');
select 'ALL SAFETY NETS OK';
rollback;
