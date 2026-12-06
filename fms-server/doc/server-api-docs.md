# FMS Server + Web — slice 2 (accounts, jobs, subscription choice)

Spring Boot 4.2 · Java 25 · PostgreSQL 17 · Spring Data JPA · JobRunr 9.1 · React 19 + antd 6 · version 0.2.0-SNAPSHOT

## What this slice contains

| Part | Content |
|---|---|
| Accounts | Sign-up with e-mail verification, sign-in, optional 2-step verification by e-mail code, forgotten password, refresh-token rotation, security trail. See `docs/saas/adr-002-accounts-jobs-onboarding.md` |
| Subscription choice (owner) | Free trial with optional consent to automatic payment, or a paid plan now (dev: simulated payment → celebration → dashboard) |
| Background jobs | JobRunr, shared by all instances through PostgreSQL: one job per outbox e-mail (with retries), outbox catch-up, security cleanup, subscription maintenance |
| Slice 1 | Vehicles, categories, audit journal, plan limit — now behind real authentication |
| Not yet | Team members, TOTP, GU Pay, the other modules |

## Run it locally

Prerequisites: JDK 25, Maven 3.9+, Node 22+, pnpm (`corepack enable pnpm`), Docker.

```bash
# 1. The subscription library, once (and after every change to it)
cd gu-subscription && mvn clean install

# 2. PostgreSQL + Mailpit (catches every e-mail: http://localhost:8025)
cd fms && docker compose up -d

# 3. API (dev profile by default)
mvn -pl fms-server -am spring-boot:run
#    Flyway V1..V4 · JobRunr creates its tables (schema jobrunr) and its 3 recurring jobs
#    dev: placeholder prices + demo owner · jobs dashboard http://localhost:8000/dashboard

# 4. Web
pnpm install
pnpm web            # http://localhost:5173 (proxies /api to :8080)
```

Demo account (dev only): `proprietaire@fms.local` / `demo-fms-2026` (organisation with a 15-day trial).
To try the whole flow, sign up with any address at http://localhost:5173/inscription and open the link in Mailpit.

**Database created with the first version of this slice (Quartz, V3__quartz.sql)?** V3 and V4 changed before any
release, so Flyway refuses that database (checksum mismatch). Recreate it: `docker compose down -v && docker compose up -d`.

### Production environment

| Variable | Meaning |
|---|---|
| `SPRING_PROFILES_ACTIVE=prod` | never `dev` (fixed keys, simulated payments, demo account) |
| `FMS_DB_URL`, `FMS_DB_USER`, `FMS_DB_PASSWORD` | PostgreSQL |
| `FMS_JWT_SECRET`, `FMS_TOKEN_SECRET` | two **different** keys: `openssl rand -base64 48` each. Start refused without them |
| `FMS_WEB_URL` | public address of the web app (links in e-mails) |
| `FMS_MAIL_HOST`, `FMS_MAIL_PORT`, `FMS_MAIL_USER`, `FMS_MAIL_PASSWORD`, `FMS_MAIL_FROM` | SMTP relay (STARTTLS required) |
| `FMS_FORWARD_HEADERS=native` | behind the reverse proxy, so client IPs are recorded |
| `FMS_JOBS_DASHBOARD` (default `false`), `FMS_JOBS_DASHBOARD_USER`, `FMS_JOBS_DASHBOARD_PASSWORD`, `FMS_JOBS_DASHBOARD_PORT` (8000) | JobRunr dashboard. Start refused if on without user and password; never expose its port to the internet (VPN / SSH tunnel) |

The reverse proxy must serve HTTPS (Secure cookie) and limit `/api/auth/*` per IP (e.g. nginx `limit_req`).

## API

### Sign-in (public, `/api/auth`)

| Method | Path | Answer |
|---|---|---|
| POST | `signup` `{organisationName, fullName, email, phone, password}` | 202 `{email}` — same answer for a known address |
| POST | `signup/resend` `{email}` | 202 |
| POST | `signup/verify` `{token}` | 200 SignInView + refresh cookie (organisation and owner created) |
| POST | `login` `{email, password}` | 200 `AUTHENTICATED` (+ cookie) or `CODE_REQUIRED` with `challenge` |
| POST | `login/code` `{challengeId, code}` · `login/code/resend` `{challengeId}` | SignInView · challenge |
| POST | `refresh` · `logout` (header `X-Requested-With` required) | SignInView + rotated cookie · 204 |
| POST | `password/forgot` `{email}` · `password/reset` `{token, password}` | 202 · 204 (all sessions closed) |

Every other `/api` call needs `Authorization: Bearer <accessToken>`.

### Account and subscription choice

| Method | Path | Notes |
|---|---|---|
| GET | `/api/me` | user, role, organisation, 2FA state |
| POST | `/api/me/two-factor/enable` `{password}` → `/confirm` `{challengeId, code}` · `/disable` `{password}` | other sessions closed, e-mail notification |
| GET | `/api/billing/options` | owner only: trial availability, payment methods, checkout mode, preference |
| POST | `/api/billing/trial` `{autoRenew, plan, billingCycle, paymentMethod, payerPhone}` | owner only; 409 `subscription_exists` |
| POST | `/api/billing/checkout` `{plan, billingCycle, paymentMethod, payerPhone}` | owner only; `PAID` (dev) / `REDIRECT` (GU Pay) / 503 `payment_unavailable` |
| PUT | `/api/billing/preference` `{autoRenew, …, version}` | owner only; automatic payment on/off |
| GET | `/api/subscription/current`, `/usage`, `/plans`, `/invoices`, `/history` | gu-subscription |
| GET/POST/PUT | `/api/vehicles`, `/api/vehicle-categories` | unchanged (slice 1) |

### Errors (RFC 9457, branch on `code`)

| `code` | HTTP | Meaning |
|---|---|---|
| `validation_failed` | 422 | `errors: [{field, messageKey, args}]` — keys from `fms-domain`, translated by each client |
| `invalid_credentials` / `email_not_verified` / `account_disabled` | 401 / 403 / 403 | sign-in refused |
| `account_locked` | 423 | `retryAfterSeconds` (+ `Retry-After`) |
| `code_invalid` / `code_expired` | 400 / 410 | `attemptsLeft` |
| `too_soon` / `too_many_codes` | 429 | e-mail asked again too early / too often |
| `token_invalid` / `token_expired` | 400 / 410 | e-mail link |
| `authentication_required` / `session_invalid` / `refresh_race` | 401 | the web refreshes once, then signs out (race: retry) |
| `access_denied` | 403 | role (subscription: owner only) |
| `server_busy` / `payment_unavailable` | 503 | |
| `stale_data` · `not_found` · `malformed_request` | 409 · 404 · 400 | |
| `no_subscription` · `subscription_inactive` · `limit_exceeded` · `feature_not_entitled` · `subscription_exists` | 402 · 402 · 403 · 403 · 409 | gu-subscription |

## How the code is organised

```
fms-server/src/main/java/com/globalunderscore/fms/server
├── platform/security   SecurityConfig (JWT, roles), AccessTokens, SecretTokens (HMAC), PasswordHasher (Argon2id,
│                       bounded), TenantContextFilter, ProblemResponses, SecurityProperties, ClientInfo
├── platform/mail       MailOutbox (transactional), EmailDispatcher (JobRunr job: send + retry), OutboundEmailEntity,
│                       EmailTemplates (fr)
├── platform/jobs       @Recurring jobs: EmailDispatchJob (catch-up), SecurityCleanupJob, SubscriptionMaintenanceJob;
│                       JobsDashboardGuard
├── platform/tenant     TenantContext (filled from the access token)
├── platform/audit      AuditLog → AuditLogEntity (jsonb snapshots, immutable)
├── platform/error      ApiProblemHandler, NotFoundException, StaleDataException
├── account             SignupService, AuthService, PasswordResetService, TwoFactorService, Sessions (refresh
│   │                   rotation), EmailCodes, LoginFailures, SecurityEvents, *Entity + *Repository per table
│   └── api             AuthController (public), MeController, RefreshCookie, requests/views
├── billing             OnboardingService (trial, checkout, preference), CheckoutGateway,
│   │                   SimulatedCheckoutGateway (dev only), BillingPreferenceEntity + repository
│   └── api             BillingController (owner only)
├── organisation        OrganisationEntity (currency, time zone), OrganisationService
├── subscription        FmsSubscriberResolver, ActiveVehiclesMeter
├── vehicle             unchanged
└── dev                 DevDataInitializer (dev profile only)
```

Rule for every module, same as `features/vehicle` on the desktop: the JPA entity only stores; the service converts to
the `fms-domain` record, runs the domain rules, adds the database checks, and writes the audit row in the same
transaction. Persistence is Spring Data JPA everywhere. A row that changes under concurrent requests (failed-login
counter, codes, refresh tokens, reset links, outbox rows) is loaded first with `@Lock(PESSIMISTIC_WRITE)` and then
changed through the entity; revocations and cleanups are JPQL bulk statements. The only native query is the sign-up
upsert (`INSERT ... ON CONFLICT`). Not JPA, on purpose: gu-subscription's own JDBC, and JobRunr's tables.

## Verification status of this slice

| Part | How it was checked |
|---|---|
| `fms-server` Java | Compiled (JDK 21, `-Xlint:all`, no warning) against the real `fms-domain` and `gu-subscription-core`, with stand-ins for the Spring / Spring Data JPA / Hibernate / Spring Security / JobRunr / Nimbus / Jakarta Mail APIs (no Maven Central access here). 21 unit tests run. **Not compiled against Spring Boot 4.2, not started**: entity mappings and JPQL are first checked at startup |
| Migrations | V1–V4 applied on PostgreSQL 16, plus JobRunr 9.1's own migrations in schema `jobrunr`; constraints and triggers refuse what they must; the native upsert and the SQL equivalent of every JPQL statement executed |
| `apps/web` | `tsc` strict, `vite build`, 12 unit tests; all screens checked in Chrome (1360 px and 390 px) against a mock of this API |

First thing to do: `mvn -pl fms-server -am verify`, then start it and send me any error. Likely spots if Boot 4.2
differs from what was assumed: the `HttpSecurity` lambdas in `SecurityConfig`, the BouncyCastle version in the pom,
a column type reported by Hibernate's schema validation at startup.
