-- Safety nets of V10 (invitations, e-mail changes, sessions, cash count), checked by hand on PostgreSQL 16 (psql -f):
-- every statement wrapped in expect_fail must be refused by the database. Runs in one transaction rolled back at the
-- end; needs organisation 1 with its delivered accounts (V5, V8).
\set ON_ERROR_STOP 1
begin;
-- fixtures
insert into app_user (email, full_name, password_hash, email_verified_at, password_changed_at)
values ('owner@exemple.cg', 'Owner', 'x', now(), now());
insert into cash_closing (organisation_id, account_id, period_start, closing_date, opening_balance, inflows, outflows,
                          transfers_in, transfers_out, expected, actual, difference, cashier, closed_at, status, created_at, updated_at)
values (1, 1, '2026-12-01', '2026-12-08', 0, 31607, 0, 0, 0, 31607, 31607, 0, 'Owner', now(), 'CLOSED', now(), now());
create temp table ids as select (select max(id) from app_user) u, (select max(id) from cash_closing) c;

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

-- invitation
insert into invitation (organisation_id, email, role, token_hash, invited_by, expires_at, last_sent_at)
select 1, 'awa@exemple.cg', 'CASHIER', 'h1', u, now() + interval '7 days', now() from ids;
select expect_fail($q$insert into invitation (organisation_id, email, role, token_hash, invited_by, expires_at, last_sent_at)
  select 1, 'awa@exemple.cg', 'ACCOUNTANT', 'h2', u, now() + interval '7 days', now() from ids$q$, 'two open invitations for one address');
select expect_fail($q$insert into invitation (organisation_id, email, role, token_hash, invited_by, expires_at, last_sent_at)
  select 1, 'paul@exemple.cg', 'OWNER', 'h3', u, now() + interval '7 days', now() from ids$q$, 'nobody is invited as owner');
select expect_fail($q$insert into invitation (organisation_id, email, role, token_hash, invited_by, expires_at, last_sent_at)
  select 1, 'Paul@exemple.cg', 'CASHIER', 'h4', u, now() + interval '7 days', now() from ids$q$, 'address in lower case');
select expect_fail($q$insert into invitation (organisation_id, email, role, token_hash, invited_by, expires_at, last_sent_at)
  select 1, 'paul@exemple.cg', 'CASHIER', 'h1', u, now() + interval '7 days', now() from ids$q$, 'token hash is unique');
select expect_fail($q$update invitation set accepted_at = now()$q$, 'accepted without its user');
select expect_fail($q$update invitation set accepted_at = now(), accepted_user = (select u from ids), cancelled_at = now()$q$,
                   'accepted and cancelled');
select expect_fail($q$delete from invitation$q$, 'invitation deleted');
update invitation set cancelled_at = now();
insert into invitation (organisation_id, email, role, token_hash, invited_by, expires_at, last_sent_at)
select 1, 'awa@exemple.cg', 'ACCOUNTANT', 'h5', u, now() + interval '7 days', now() from ids;  -- allowed once cancelled

-- e-mail change
select expect_fail($q$insert into email_change (user_id, new_email, token_hash, expires_at)
  select u, 'New@exemple.cg', 'e1', now() + interval '1 hour' from ids$q$, 'new address in lower case');

-- sessions
insert into refresh_token (user_id, family_id, token_hash, expires_at, family_expires_at, revoked_at, revoke_reason)
select u, gen_random_uuid(), 'r0', now() + interval '1 day', now() + interval '1 day', now(), 'SIGNED_OUT_REMOTELY' from ids;
select expect_fail($q$insert into refresh_token (user_id, family_id, token_hash, expires_at, family_expires_at, revoked_at, revoke_reason)
  select u, gen_random_uuid(), 'r1', now() + interval '1 day', now() + interval '1 day', now(), 'WHATEVER' from ids$q$,
                   'unknown revoke reason');

-- cash count
insert into cash_count_line (organisation_id, closing_id, kind, face_value, quantity)
select 1, c, 'NOTE', 10000, 3 from ids;
select expect_fail($q$insert into cash_count_line (organisation_id, closing_id, kind, face_value, quantity)
  select 1, c, 'NOTE', 10000, 1 from ids$q$, 'denomination counted twice');
select expect_fail($q$insert into cash_count_line (organisation_id, closing_id, kind, face_value, quantity)
  select 1, c, 'COIN', 100, 0 from ids$q$, 'zero quantity is not stored');
select expect_fail($q$insert into cash_count_line (organisation_id, closing_id, kind, face_value, quantity)
  select 1, c, 'BILL', 100, 1 from ids$q$, 'unknown kind');
select expect_fail($q$insert into cash_count_line (organisation_id, closing_id, kind, face_value, quantity)
  select 2, c, 'COIN', 100, 1 from ids$q$, 'count under another organisation than its closing');
select expect_fail($q$update cash_count_line set quantity = 4$q$, 'count changed');
select expect_fail($q$delete from cash_count_line$q$, 'count deleted');

rollback;
