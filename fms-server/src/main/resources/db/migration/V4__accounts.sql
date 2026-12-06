-- FMS SaaS — online accounts (ADR SaaS-002): sign-up, users and memberships, sessions, e-mail codes, outbox of
-- e-mails, security trail, billing preference chosen at onboarding.
-- Every secret sent by e-mail (link token, 6-digit code) or kept by the browser (refresh token) is stored only as
-- an HMAC-SHA256 (hex, 64 chars) keyed with a server secret: a copy of the database alone cannot be replayed.
-- Mapped with JPA (entities in account/, billing/, platform/mail/); Hibernate validates these columns at startup.

-- ---------------------------------------------------------------- sign-up waiting for e-mail verification
-- Nothing else exists for a sign-up until its link is clicked: no user, no organisation, no trial.
create table signup_request (
                                id                bigint generated always as identity primary key,
                                email             varchar(254) not null,
                                organisation_name varchar(120) not null,
                                full_name         varchar(60)  not null,
                                phone             varchar(20)  not null,
                                password_hash     varchar(255) not null,
                                token_hash        varchar(64)  not null,
                                expires_at        timestamptz  not null,
                                last_sent_at      timestamptz  not null,
                                created_at        timestamptz  not null default now(),
                                constraint signup_request_email_lower check (email = lower(email))
);

create unique index signup_request_email_uq on signup_request (email);
create unique index signup_request_token_uq on signup_request (token_hash);

-- ---------------------------------------------------------------- users and their organisation
create table app_user (
                          id                  bigint generated always as identity primary key,
                          email               varchar(254) not null,
                          full_name           varchar(60)  not null,
                          phone               varchar(20),
                          password_hash       varchar(255) not null,
                          status              varchar(20)  not null default 'ACTIVE',
                          email_verified_at   timestamptz  not null,
                          two_factor_enabled  boolean      not null default false,
                          failed_logins       integer      not null default 0,
                          locked_until        timestamptz,
                          last_login_at       timestamptz,
                          password_changed_at timestamptz  not null,
                          created_at          timestamptz  not null default now(),
                          updated_at          timestamptz  not null default now(),
                          version             bigint       not null default 0,
                          constraint app_user_email_lower check (email = lower(email)),
                          constraint app_user_status check (status in ('ACTIVE', 'DISABLED')),
                          constraint app_user_failed_logins check (failed_logins >= 0)
);

create unique index app_user_email_uq on app_user (email);

-- A user leaves as DISABLED: the audit journal and the security trail keep pointing at the row.
create trigger app_user_no_delete
    before delete on app_user
    for each row execute function fms_forbid_change();

create table membership (
                            id              bigint generated always as identity primary key,
                            user_id         bigint      not null references app_user (id),
                            organisation_id bigint      not null references organization (id),
                            role            varchar(20) not null,
                            created_at      timestamptz not null default now(),
                            constraint membership_role check (role in ('OWNER', 'FLEET_MANAGER', 'CASHIER', 'ACCOUNTANT'))
);

-- Version 1: a user works for one organisation. Dropping this index later allows an accountant for several fleets.
create unique index membership_user_uq on membership (user_id);
-- One owner per organisation: the owner alone chooses and pays the subscription.
create unique index membership_owner_uq on membership (organisation_id) where role = 'OWNER';
create index membership_organisation_idx on membership (organisation_id);

-- ---------------------------------------------------------------- sessions (refresh tokens, rotated)
-- One row per issued refresh token. A family is one login on one device; every refresh revokes the presented
-- token (ROTATED) and issues the next one in the same family. A ROTATED token presented again after the grace
-- delay means it was copied: the whole family is revoked (REUSE_DETECTED).
create table refresh_token (
                               id                bigint generated always as identity primary key,
                               user_id           bigint      not null references app_user (id),
                               family_id         uuid        not null,
                               token_hash        varchar(64) not null,
                               expires_at        timestamptz not null,
                               family_expires_at timestamptz not null,
                               created_at        timestamptz not null default now(),
                               revoked_at        timestamptz,
                               revoke_reason     varchar(30),
                               user_agent        varchar(255),
                               ip_address        varchar(45),
                               constraint refresh_token_revoked check ((revoked_at is null) = (revoke_reason is null)),
                               constraint refresh_token_reason check (revoke_reason in
                                                                      ('ROTATED', 'LOGOUT', 'REUSE_DETECTED', 'PASSWORD_RESET', 'TWO_FACTOR_CHANGED', 'USER_DISABLED')),
                               constraint refresh_token_expiry check (expires_at <= family_expires_at)
);

create unique index refresh_token_hash_uq on refresh_token (token_hash);
create index refresh_token_family_idx on refresh_token (family_id);
create index refresh_token_user_live_idx on refresh_token (user_id) where revoked_at is null;

-- ---------------------------------------------------------------- 6-digit codes sent by e-mail
create table email_code (
                            id           uuid        primary key,
                            user_id      bigint      not null references app_user (id),
                            purpose      varchar(20) not null,
                            code_hash    varchar(64) not null,
                            attempts     integer     not null default 0,
                            sends        integer     not null default 1,
                            expires_at   timestamptz not null,
                            last_sent_at timestamptz not null,
                            consumed_at  timestamptz,
                            created_at   timestamptz not null default now(),
                            constraint email_code_purpose check (purpose in ('LOGIN', 'ENABLE_2FA')),
                            constraint email_code_counts check (attempts >= 0 and sends >= 1)
);

create index email_code_user_idx on email_code (user_id, created_at desc);

create table password_reset (
                                id         bigint generated always as identity primary key,
                                user_id    bigint      not null references app_user (id),
                                token_hash varchar(64) not null,
                                expires_at timestamptz not null,
                                used_at    timestamptz,
                                created_at timestamptz not null default now()
);

create unique index password_reset_token_uq on password_reset (token_hash);
create index password_reset_user_idx on password_reset (user_id, created_at desc);

-- ---------------------------------------------------------------- security trail (immutable)
create table security_event (
                                id              bigint generated always as identity primary key,
                                user_id         bigint references app_user (id),
                                organisation_id bigint references organization (id),
                                event           varchar(40)  not null,
                                ip_address      varchar(45),
                                user_agent      varchar(255),
                                detail          jsonb,
                                occurred_at     timestamptz  not null default now()
);

create index security_event_user_idx on security_event (user_id, occurred_at desc);
create index security_event_organisation_idx on security_event (organisation_id, occurred_at desc);

create trigger security_event_immutable
    before update or delete on security_event
    for each row execute function fms_forbid_change();

-- ---------------------------------------------------------------- outbox of e-mails
-- Written in the transaction of the change that needs the e-mail. After commit, one JobRunr job per e-mail sends it
-- and retries it (job id = this id, so enqueuing twice creates one job). The body may hold a link or a code: it is
-- erased as soon as the e-mail is sent or abandoned.
create table outbound_email (
                                id          uuid         primary key,
                                kind        varchar(40)  not null,
                                recipient   varchar(254) not null,
                                subject     varchar(200) not null,
                                body_text   text,
                                body_html   text,
                                status      varchar(12)  not null default 'PENDING',
                                attempts    integer      not null default 0,
                                sent_at     timestamptz,
                                last_error  varchar(500),
                                created_at  timestamptz  not null default now(),
                                constraint outbound_email_status check (status in ('PENDING', 'SENT', 'FAILED')),
                                constraint outbound_email_attempts check (attempts >= 0),
                                constraint outbound_email_erased check (status = 'PENDING' or (body_text is null and body_html is null)),
                                constraint outbound_email_body check (status <> 'PENDING' or body_text is not null)
);

-- E-mails whose job was never created (instance stopped right after the commit): picked up by EmailDispatchJob.
create index outbound_email_pending_idx on outbound_email (created_at) where status = 'PENDING';
-- Anti-spam of the public forms: "was this kind of e-mail sent to this address in the last minute?"
create index outbound_email_recipient_idx on outbound_email (recipient, kind, created_at desc);

-- ---------------------------------------------------------------- billing preference (onboarding)
-- What the owner agreed to for after the trial. Payment itself is GU Pay's job; FMS never stores card data.
create table billing_preference (
                                    organisation_id bigint      primary key references organization (id),
                                    auto_renew      boolean     not null,
                                    plan_code       varchar(50),
                                    billing_cycle   varchar(20),
                                    payment_method  varchar(20),
                                    payer_phone     varchar(20),
                                    consented_at    timestamptz,
                                    consented_by    bigint references app_user (id),
                                    updated_at      timestamptz not null,
                                    version         bigint      not null default 0,
                                    constraint billing_preference_cycle check (billing_cycle in ('MONTHLY', 'QUARTERLY', 'SEMI_ANNUAL', 'ANNUAL')),
                                    constraint billing_preference_method check (payment_method in ('MTN_MOMO', 'AIRTEL_MONEY', 'CARD')),
                                    constraint billing_preference_complete check (not auto_renew or (plan_code is not null and billing_cycle is not null
                                        and payment_method is not null and consented_at is not null and consented_by is not null)),
                                    constraint billing_preference_phone check (not auto_renew or payment_method = 'CARD' or payer_phone is not null)
);
