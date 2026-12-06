-- Background jobs (JobRunr). Its tables live in their own schema so they never mix with business tables.
-- JobRunr creates and upgrades them itself at startup (jobrunr.database.table-prefix: "jobrunr."), after Flyway,
-- and records its own migrations in jobrunr.jobrunr_migrations: upgrading the JobRunr version needs no script here.
-- Its tables hold job definitions only (class, method, ids): never an e-mail body, a code or a token.

create schema if not exists jobrunr;
