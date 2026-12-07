-- FMS SaaS — sign-out after inactivity (ADR SaaS-004).
-- The delay itself is a simple setting of the organisation ('security.idleTimeoutMinutes', 5 to 60, absent = 30).
-- Never edit this file once delivered: add a new migration.

-- Last activity reported by the browser of this session (POST /api/auth/activity, at most once a minute while the
-- user works). A refresh is refused once the session has been idle longer than the organisation's delay.
alter table refresh_token add column last_activity_at timestamptz;

alter table refresh_token drop constraint refresh_token_reason;
alter table refresh_token add constraint refresh_token_reason check (revoke_reason in
                                                                     ('ROTATED', 'LOGOUT', 'REUSE_DETECTED', 'PASSWORD_RESET', 'TWO_FACTOR_CHANGED', 'USER_DISABLED', 'IDLE_TIMEOUT'));
