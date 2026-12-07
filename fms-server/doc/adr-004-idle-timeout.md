# ADR SaaS-004 — Automatic sign-out after inactivity

Date: 07/12/2026 · Status: accepted · Code: `fms-server` 0.3.0-SNAPSHOT (Flyway V6), `apps/web` 0.3.0, `fms-domain` (`SessionPolicy`)

## Context
The owner asked for an automatic sign-out after a period without activity, set in Settings › Security, between
5 minutes and 1 hour, 30 minutes by default. Decided the same day: the **owner** sets it and it applies to **every
member** of the organisation (a cashier cannot lengthen it on a shared counter computer).

## Decisions

| # | Decision | Reason | Consequence |
|---|---|---|---|
| 1 | Rule in `fms-domain`: `SessionPolicy(idleTimeoutMinutes)`, 5 ≤ value ≤ 60, default 30, message key `security.idleTimeout.range` | One rule for the three products (§3); the desktop can use it for its own lock later | Invalid stored value → default; out of range on read → clamped |
| 2 | Stored as the organisation setting `security.idleTimeoutMinutes` (form `security`, section `SECURITY` = owner only), `GET/PUT /api/settings/security` | Same engine as the other settings (versioned form, audit `setting`) | Everyone reads it; only the owner changes it. Not gated by plan: security never depends on the subscription (§12, §23) |
| 3 | **Client timer** (`useIdleLogout`): activity = pointer, keyboard, wheel, touch, scroll, in **any tab** of the browser (last activity shared through `localStorage`); warning modal one minute before ("Rester connecté" / "Se déconnecter"); at the delay `logout("idle")` in every tab; sign-in page shows "déconnecté après une période d'inactivité" | The user must see the sign-out coming; working in one tab must not sign out the others | A tab whose script is stopped (laptop asleep) checks at once on wake-up (`visibilitychange`) |
| 4 | **Server backstop**: `POST /api/auth/activity` (refresh cookie + `X-Requested-With`), sent at most once a minute while there is activity, stores `refresh_token.last_activity_at`. `POST /api/auth/refresh` and `POST /api/auth/activity` refuse a session idle for longer than delay + 2 min (cookie cleared): family revoked `IDLE_TIMEOUT`, 401 `session_idle_timeout`, security event `SESSION_IDLE_TIMEOUT` | A closed tab, a stopped script or a modified client must not keep a session alive | The 2 min margin covers the ping interval and clock drift |
| 5 | Delay delivered with `/api/me` (`MeView.idleTimeoutMinutes`); the web aligns it after a save | No extra call per page | Another member's open tab picks up a new delay at its next `/api/me` or refresh |

## Known limit
The access token (15 min) stays valid until it expires: with a delay shorter than 15 minutes, a stolen access token can
outlive the sign-out by at most its remaining lifetime. The refresh is refused, so the session cannot be extended.
Shortening the access token or checking activity on every call was rejected: cost on every request for a
marginal gain.

## Tests
`SessionPolicyTest` (domain), `SecurityPolicyServiceTest`, `RefreshTokenActivityTest`, `SettingsSectionTest`
(server), `idle.test.ts` (web: warning window, expiry, report throttle).

