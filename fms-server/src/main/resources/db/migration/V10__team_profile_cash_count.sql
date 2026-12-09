-- FMS SaaS — team members (invitations), profile (e-mail change, sessions signed out remotely) and the count of notes
-- and coins at the closing of a cash account (ADR SaaS-008).
-- Never edit this file once delivered: add a new migration.

-- ---------------------------------------------------------------- invitations (owner only)
-- The link e-mailed to the invitee carries a secret token; only its hash is stored. Accepting it creates the user
-- (the click verified the address) and his membership with the chosen role. An open invitation reserves a seat of
-- the plan's "users" limit until it is accepted, cancelled or expired.
create table invitation (
                            id              bigint generated always as identity primary key,
                            organisation_id bigint        not null references organization (id),
                            email           varchar(254)  not null,
                            role            varchar(20)   not null,
                            token_hash      varchar(64)   not null,
                            invited_by      bigint        not null references app_user (id),
                            expires_at      timestamptz   not null,
                            last_sent_at    timestamptz   not null,
                            accepted_at     timestamptz,
                            accepted_user   bigint references app_user (id),
                            cancelled_at    timestamptz,
                            created_at      timestamptz   not null default now(),
                            constraint invitation_email_lower check (email = lower(email)),
                            constraint invitation_role check (role in ('FLEET_MANAGER', 'CASHIER', 'ACCOUNTANT')),
                            constraint invitation_closed check (accepted_at is null or cancelled_at is null),
                            constraint invitation_accepted check ((accepted_at is null) = (accepted_user is null))
);

create unique index invitation_token_uq on invitation (token_hash);
create unique index invitation_open_uq on invitation (organisation_id, email)
    where accepted_at is null and cancelled_at is null;
create index invitation_organisation_idx on invitation (organisation_id, created_at desc);

create trigger invitation_no_delete
    before delete on invitation
    for each row execute function fms_forbid_change();

-- ---------------------------------------------------------------- change of e-mail address
-- The new address is used only once the link sent to it has been opened; the old address is told.
create table email_change (
                              id         bigint generated always as identity primary key,
                              user_id    bigint       not null references app_user (id),
                              new_email  varchar(254) not null,
                              token_hash varchar(64)  not null,
                              expires_at timestamptz  not null,
                              used_at    timestamptz,
                              cancelled_at timestamptz,
                              created_at timestamptz  not null default now(),
                              constraint email_change_lower check (new_email = lower(new_email))
);

create unique index email_change_token_uq on email_change (token_hash);
create index email_change_user_idx on email_change (user_id, created_at desc);

-- ---------------------------------------------------------------- sessions signed out from the profile
alter table refresh_token drop constraint refresh_token_reason;
alter table refresh_token add constraint refresh_token_reason check (revoke_reason in
                                                                     ('ROTATED', 'LOGOUT', 'REUSE_DETECTED', 'PASSWORD_RESET', 'TWO_FACTOR_CHANGED', 'USER_DISABLED', 'IDLE_TIMEOUT',
                                                                      'SIGNED_OUT_REMOTELY', 'PASSWORD_CHANGED', 'ROLE_CHANGED'));

-- ---------------------------------------------------------------- count of notes and coins at a cash closing
-- Written with the closing, never changed nor deleted. The closing's actual balance is the total counted.
alter table cash_closing add constraint cash_closing_org_id_uq unique (organisation_id, id);

create table cash_count_line (
                                 id              bigint generated always as identity primary key,
                                 organisation_id bigint      not null references organization (id),
                                 closing_id      bigint      not null,
                                 kind            varchar(4)  not null,
                                 face_value      bigint      not null,
                                 quantity        bigint      not null,
                                 constraint cash_count_line_closing_fk foreign key (organisation_id, closing_id)
                                     references cash_closing (organisation_id, id),
                                 constraint cash_count_line_kind check (kind in ('NOTE', 'COIN')),
                                 constraint cash_count_line_values check (face_value > 0 and quantity > 0),
                                 constraint cash_count_line_uq unique (closing_id, kind, face_value)
);

create trigger cash_count_line_frozen
    before update or delete on cash_count_line
    for each row execute function fms_forbid_change();
