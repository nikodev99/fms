-- Safety nets of V8, checked by hand on PostgreSQL 16 (psql -f): every statement wrapped in expect_fail must be
-- refused by the database. Runs in one transaction rolled back at the end; needs organisation 1 with its delivered
-- categories and accounts (V5, V8).
\set ON_ERROR_STOP 1
begin;
-- fixtures
insert into organisation_setting values (1, 'operations.startDate', '2026-12-01', 1, now())
on conflict (organisation_id, setting_key) do update set value = excluded.value;
update financial_account set opening_date = '2026-12-01', opening_balance = 10000 where id = 1;
insert into vehicle_category (organisation_id, name, created_at, updated_at) values (1, 'Taxi', now(), now());
insert into vehicle (organisation_id, registration, make, model, category_id, status, service_date, created_at, updated_at)
select 1, 'BZ 1', 'Toyota', 'Corolla', id, 'ACTIVE', '2026-11-01', now(), now() from vehicle_category where organisation_id = 1 limit 1;
insert into driver (organisation_id, last_name, first_name, phone, status, pay_scheme, fixed_salary, created_at, updated_at)
values (1, 'NGOMA', 'Paul', '06', 'ACTIVE', 'FIXED', 100000, now(), now());
create temp table ids as select (select id from vehicle where registration='BZ 1') v, (select max(id) from driver) d,
                                (select id from transaction_category where organisation_id=1 and code='COLLECTION') c_col,
                                (select id from transaction_category where organisation_id=1 and code='MAINTENANCE') c_mnt,
                                (select id from transaction_category where organisation_id=1 and code='CASH_SURPLUS') c_sur,
                                (select id from transaction_category where organisation_id=1 and direction='OUTFLOW' and code is null and nature='OPERATING' limit 1) c_out;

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

-- ledger: valid inflow
insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, vehicle_id, driver_id, source, source_id, user_name, created_at, updated_at)
select 1, '2026-12-02', now(), 'INFLOW', c_col, 'OPERATING', 1, 5000, v, d, 'COLLECTION', 1, 'x', now(), now() from ids;
select expect_fail($q$insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, user_name, created_at, updated_at)
  select 1, '2026-11-30', now(), 'OUTFLOW', c_out, 'OPERATING', 1, 10, 'MANUAL', 'x', now(), now() from ids$q$, 'before start date');
select expect_fail($q$insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, user_name, created_at, updated_at)
  select 1, '2026-12-02', now(), 'INFLOW', c_out, 'OPERATING', 1, 10, 'MANUAL', 'x', now(), now() from ids$q$, 'wrong direction');
select expect_fail($q$insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, user_name, created_at, updated_at)
  select 1, '2026-12-02', now(), 'OUTFLOW', c_out, 'FINANCING', 1, 10, 'MANUAL', 'x', now(), now() from ids$q$, 'wrong nature');
select expect_fail($q$delete from financial_transaction$q$, 'delete transaction');
select expect_fail($q$update financial_transaction set tx_date = '2026-12-03'$q$, 'change date');
-- collection transaction: amount can change while not reversed
update financial_transaction set amount = 6000 where source = 'COLLECTION';
insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, user_name, created_at, updated_at)
select 1, '2026-12-02', now(), 'OUTFLOW', c_out, 'OPERATING', 1, 100, 'MANUAL', 'x', now(), now() from ids;
select expect_fail($q$update financial_transaction set amount = 1 where source = 'MANUAL'$q$, 'change manual amount');
-- reversal of the manual one (opposite direction)
insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, reversal_of_id, user_name, created_at, updated_at)
select 1, '2026-12-03', now(), 'INFLOW', c_out, 'OPERATING', 1, 100, 'MANUAL', (select id from financial_transaction where source='MANUAL' and reversal_of_id is null), 'x', now(), now() from ids;
update financial_transaction set reversed_by_id = (select max(id) from financial_transaction) where source='MANUAL' and reversal_of_id is null;
select expect_fail($q$update financial_transaction set reversed_by_id = null where source='MANUAL' and reversal_of_id is null$q$, 'unlink reversal');
-- account opening frozen
select expect_fail($q$update financial_account set opening_balance = 1 where id = 1$q$, 'opening frozen');
update financial_account set name = 'Caisse centrale' where id = 1;
select expect_fail($q$delete from financial_account where id = 2$q$, 'delete account');
-- closing locks the period
insert into cash_closing (organisation_id, account_id, period_start, closing_date, opening_balance, inflows, outflows, transfers_in, transfers_out, expected, actual, difference, explanation, cashier, closed_at, status, created_at, updated_at)
values (1, 1, '2026-12-01', '2026-12-03', 10000, 6100, 100, 0, 0, 16000, 16500, 500, 'compté', 'x', now(), 'CLOSED', now(), now());
insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, source_id, user_name, created_at, updated_at)
select 1, '2026-12-03', now(), 'INFLOW', c_sur, 'OPERATING', 1, 500, 'CASH_CLOSING', (select max(id) from cash_closing), 'x', now(), now() from ids;
update cash_closing set difference_transaction_id = (select max(id) from financial_transaction) where id = (select max(id) from cash_closing);
select expect_fail($q$insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, source, user_name, created_at, updated_at)
  select 1, '2026-12-03', now(), 'OUTFLOW', c_out, 'OPERATING', 1, 10, 'MANUAL', 'x', now(), now() from ids$q$, 'dated in closed period');
select expect_fail($q$update financial_transaction set amount = 7000 where source = 'COLLECTION'$q$, 'collection in closed period');
select expect_fail($q$update cash_closing set actual = 1$q$, 'closing figures');
select expect_fail($q$insert into cash_closing (organisation_id, account_id, period_start, closing_date, opening_balance, inflows, outflows, transfers_in, transfers_out, expected, actual, difference, cashier, closed_at, status, created_at, updated_at)
  values (1, 2, '2026-12-01', '2026-12-03', 0, 0, 0, 0, 0, 0, 5, 5, 'x', now(), 'CLOSED', now(), now())$q$, 'unexplained difference');
update cash_closing set status = 'REOPENED', reopen_reason = 'erreur', reopened_at = now();
select expect_fail($q$update cash_closing set status = 'CLOSED', reopen_reason = null$q$, 'reopened is final');
-- collections
insert into collection_entry (organisation_id, entry_date, recorded_at, driver_id, vehicle_id, account_id, amount, kind, status, cashier, created_at, updated_at)
select 1, '2026-12-04', now(), d, v, 1, 5000, 'COLLECTION', 'VALID', 'x', now(), now() from ids;
select expect_fail($q$insert into collection_entry (organisation_id, entry_date, recorded_at, driver_id, vehicle_id, account_id, amount, kind, status, cashier, created_at, updated_at)
  select 1, '2026-11-04', now(), d, v, 1, 5000, 'COLLECTION', 'VALID', 'x', now(), now() from ids$q$, 'collection before start');
select expect_fail($q$update collection_entry set entry_date = '2026-12-05'$q$, 'collection date fixed');
select expect_fail($q$insert into collection_entry (organisation_id, entry_date, recorded_at, driver_id, vehicle_id, account_id, amount, kind, status, cashier, created_at, updated_at)
  select 1, '2026-12-04', now(), d, v, 1, 5000, 'CREDIT_NOTE', 'VALID', 'x', now(), now() from ids$q$, 'credit note without origin');
-- daily point and driver ledger
insert into daily_point (organisation_id, point_date, driver_id, vehicle_id, expected, received, difference, situation, validated_by, validated_at, created_at, updated_at)
select 1, '2026-12-04', d, v, 6000, 5000, -1000, 'NORMAL', 'x', now(), now(), now() from ids;
select expect_fail($q$insert into daily_point (organisation_id, point_date, driver_id, vehicle_id, expected, received, difference, situation, validated_by, validated_at, created_at, updated_at)
  select 1, '2026-12-04', d, v, 0, 0, 0, 'NORMAL', 'x', now(), now(), now() from ids$q$, 'second point same day');
select expect_fail($q$update daily_point set received = 1$q$, 'point frozen');
select expect_fail($q$insert into daily_point (organisation_id, point_date, driver_id, vehicle_id, expected, received, difference, situation, validated_by, validated_at, created_at, updated_at)
  select 1, '2026-12-05', d, v, 0, 0, 0, 'EXEMPT', 'x', now(), now(), now() from ids$q$, 'exempt without reason');
insert into driver_ledger (organisation_id, entry_date, recorded_at, driver_id, rubric, amount, source, source_id, label, user_name, created_at)
select 1, '2026-12-04', now(), d, 'SHORTAGE', 1000, 'DAILY_POINT', 1, 'Point', 'x', now() from ids;
select expect_fail($q$delete from driver_ledger$q$, 'ledger delete');
-- maintenance payments
insert into maintenance_event (organisation_id, vehicle_id, type_id, kind, event_date, cost, status, created_at, updated_at)
select 1, v, 1, 'SERVICE', '2026-12-04', 3000, 'RECORDED', now(), now() from ids;
insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, vehicle_id, source, source_id, user_name, created_at, updated_at)
select 1, '2026-12-05', now(), 'OUTFLOW', c_mnt, 'OPERATING', 1, 2000, v, 'MAINTENANCE', (select max(id) from maintenance_event), 'x', now(), now() from ids;
select expect_fail($q$insert into financial_transaction (organisation_id, tx_date, recorded_at, direction, category_id, nature, account_id, amount, vehicle_id, source, source_id, user_name, created_at, updated_at)
  select 1, '2026-12-05', now(), 'OUTFLOW', c_mnt, 'OPERATING', 1, 1001, v, 'MAINTENANCE', (select max(id) from maintenance_event), 'x', now(), now() from ids$q$, 'pay beyond cost');
select expect_fail($q$update maintenance_event set cost = 1999$q$, 'cost below paid');
select expect_fail($q$update maintenance_event set status = 'CANCELLED', cancel_reason = 'x'$q$, 'cancel paid');
update maintenance_event set cost = 2500;
-- transfer
insert into account_transfer (organisation_id, transfer_date, from_account_id, to_account_id, amount, status, user_name, created_at, updated_at)
values (1, '2026-12-05', 1, 2, 1000, 'VALID', 'x', now(), now());
select expect_fail($q$update account_transfer set amount = 2$q$, 'transfer frozen');
select expect_fail($q$insert into account_transfer (organisation_id, transfer_date, from_account_id, to_account_id, amount, status, user_name, created_at, updated_at)
  values (1, '2026-12-05', 1, 1, 1000, 'VALID', 'x', now(), now())$q$, 'same account');
select 'ALL SAFETY NETS OK';
rollback;
