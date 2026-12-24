-- =====================================================================================
-- api-ai | Auth + multi-tenant migration
-- Date: 2026-12-24
-- Target: PostgreSQL
--
-- WHY THIS SCRIPT EXISTS
-- ----------------------
-- The application runs with `spring.jpa.hibernate.ddl-auto=update`. Hibernate will add
-- the new tables and the new `business_id` columns, but it will NOT:
--   * backfill `business_id` on existing rows;
--   * drop the old global UNIQUE constraint on `barbers.name`;
--   * turn the new columns into NOT NULL.
-- This script does exactly those three things, plus it creates everything from scratch
-- if you prefer to run it before the application starts.
--
-- PREREQUISITES / ORDER
-- ---------------------
--  1. TAKE A BACKUP (`pg_dump`) before running anything.
--  2. Run this script against the application database with the application STOPPED,
--     or at least before any request is served by the new version.
--  3. Set the :seed_business_name below to the SAME value you will use in
--     AUTH_BOOTSTRAP_BUSINESS_NAME, so the bootstrap runner reuses this business
--     instead of creating a second one.
--  4. Start the application with AUTH_BOOTSTRAP_* set to create the OWNER user.
--     (This script intentionally does NOT create users: password hashing is done by
--     the application with BCrypt and no password should ever live in a SQL file.)
--
-- The script is idempotent: running it twice is safe.
-- =====================================================================================

\set ON_ERROR_STOP on

BEGIN;

-- -------------------------------------------------------------------------------------
-- 0. Seed business name. Change it here (and keep AUTH_BOOTSTRAP_BUSINESS_NAME in sync).
-- -------------------------------------------------------------------------------------
CREATE TEMP TABLE _migration_params (seed_business_name text NOT NULL) ON COMMIT DROP;
INSERT INTO _migration_params (seed_business_name) VALUES ('Irmandade Barbearia');

-- -------------------------------------------------------------------------------------
-- 1. New identity / tenant tables
-- -------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS businesses (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(255) NOT NULL,
    segment     VARCHAR(255),
    timezone    VARCHAR(255) NOT NULL DEFAULT 'America/Sao_Paulo',
    status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at  TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS user_accounts (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    name          VARCHAR(255) NOT NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at    TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT uk_user_accounts_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS memberships (
    id          BIGSERIAL PRIMARY KEY,
    business_id BIGINT      NOT NULL REFERENCES businesses (id),
    user_id     BIGINT      NOT NULL REFERENCES user_accounts (id),
    role        VARCHAR(20) NOT NULL,
    created_at  TIMESTAMP   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMP   NOT NULL DEFAULT now(),
    CONSTRAINT uk_memberships_business_user UNIQUE (business_id, user_id)
);

CREATE TABLE IF NOT EXISTS refresh_tokens (
    id             BIGSERIAL PRIMARY KEY,
    user_id        BIGINT      NOT NULL REFERENCES user_accounts (id),
    business_id    BIGINT      NOT NULL REFERENCES businesses (id),
    token_hash     VARCHAR(64) NOT NULL,
    family_id      VARCHAR(36) NOT NULL,
    expires_at     TIMESTAMP   NOT NULL,
    revoked_at     TIMESTAMP,
    replaced_by_id BIGINT,
    created_at     TIMESTAMP   NOT NULL DEFAULT now(),
    CONSTRAINT uk_refresh_tokens_token_hash UNIQUE (token_hash)
);

CREATE INDEX IF NOT EXISTS ix_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX IF NOT EXISTS ix_memberships_user      ON memberships (user_id);

-- -------------------------------------------------------------------------------------
-- 2. Seed business (idempotent)
-- -------------------------------------------------------------------------------------
INSERT INTO businesses (name, segment, timezone, status)
SELECT p.seed_business_name, 'barbershop', 'America/Sao_Paulo', 'ACTIVE'
FROM _migration_params p
WHERE NOT EXISTS (
    SELECT 1 FROM businesses b WHERE lower(b.name) = lower(p.seed_business_name)
);

-- -------------------------------------------------------------------------------------
-- 3. Add business_id to the existing business tables (nullable first)
-- -------------------------------------------------------------------------------------
ALTER TABLE barbers       ADD COLUMN IF NOT EXISTS business_id BIGINT;
ALTER TABLE schedules     ADD COLUMN IF NOT EXISTS business_id BIGINT;
ALTER TABLE bookings      ADD COLUMN IF NOT EXISTS business_id BIGINT;
ALTER TABLE service_type  ADD COLUMN IF NOT EXISTS business_id BIGINT;
-- NOTE: Hibernate names the ServiceType table `service_type` (default naming strategy).
-- If your database uses a different name, adjust the four statements above accordingly.

-- -------------------------------------------------------------------------------------
-- 4. Backfill every pre-existing row to the seed business
-- -------------------------------------------------------------------------------------
UPDATE barbers      SET business_id = (SELECT b.id FROM businesses b JOIN _migration_params p ON lower(b.name) = lower(p.seed_business_name)) WHERE business_id IS NULL;
UPDATE schedules    SET business_id = (SELECT b.id FROM businesses b JOIN _migration_params p ON lower(b.name) = lower(p.seed_business_name)) WHERE business_id IS NULL;
UPDATE bookings     SET business_id = (SELECT b.id FROM businesses b JOIN _migration_params p ON lower(b.name) = lower(p.seed_business_name)) WHERE business_id IS NULL;
UPDATE service_type SET business_id = (SELECT b.id FROM businesses b JOIN _migration_params p ON lower(b.name) = lower(p.seed_business_name)) WHERE business_id IS NULL;

-- -------------------------------------------------------------------------------------
-- 5. Replace the global UNIQUE(name) on barbers with UNIQUE(business_id, name)
--    The old constraint was created by Hibernate with a generated name (uk*...), so we
--    drop every single-column unique constraint on barbers(name) whatever its name is.
-- -------------------------------------------------------------------------------------
DO $$
DECLARE
    constraint_record RECORD;
BEGIN
    FOR constraint_record IN
        SELECT con.conname
        FROM pg_constraint con
        JOIN pg_class rel ON rel.oid = con.conrelid
        JOIN pg_attribute att ON att.attrelid = rel.oid AND att.attnum = ANY (con.conkey)
        WHERE rel.relname = 'barbers'
          AND con.contype = 'u'
          AND array_length(con.conkey, 1) = 1
          AND att.attname = 'name'
    LOOP
        EXECUTE format('ALTER TABLE barbers DROP CONSTRAINT %I', constraint_record.conname);
    END LOOP;
END
$$;

-- Same treatment for a plain unique index (not backed by a constraint).
DO $$
DECLARE
    index_record RECORD;
BEGIN
    FOR index_record IN
        SELECT cls.relname
        FROM pg_index idx
        JOIN pg_class cls ON cls.oid = idx.indexrelid
        JOIN pg_class tbl ON tbl.oid = idx.indrelid
        WHERE tbl.relname = 'barbers'
          AND idx.indisunique
          AND NOT idx.indisprimary
          AND idx.indnatts = 1
          AND (SELECT attname FROM pg_attribute WHERE attrelid = tbl.oid AND attnum = idx.indkey[0]) = 'name'
          AND NOT EXISTS (SELECT 1 FROM pg_constraint c WHERE c.conindid = idx.indexrelid)
    LOOP
        EXECUTE format('DROP INDEX %I', index_record.relname);
    END LOOP;
END
$$;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_barbers_business_name') THEN
        ALTER TABLE barbers ADD CONSTRAINT uk_barbers_business_name UNIQUE (business_id, name);
    END IF;
END
$$;

-- -------------------------------------------------------------------------------------
-- 6. Only now enforce NOT NULL + foreign keys
-- -------------------------------------------------------------------------------------
ALTER TABLE barbers      ALTER COLUMN business_id SET NOT NULL;
ALTER TABLE schedules    ALTER COLUMN business_id SET NOT NULL;
ALTER TABLE bookings     ALTER COLUMN business_id SET NOT NULL;
ALTER TABLE service_type ALTER COLUMN business_id SET NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_barbers_business') THEN
        ALTER TABLE barbers ADD CONSTRAINT fk_barbers_business FOREIGN KEY (business_id) REFERENCES businesses (id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_schedules_business') THEN
        ALTER TABLE schedules ADD CONSTRAINT fk_schedules_business FOREIGN KEY (business_id) REFERENCES businesses (id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_bookings_business') THEN
        ALTER TABLE bookings ADD CONSTRAINT fk_bookings_business FOREIGN KEY (business_id) REFERENCES businesses (id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_service_type_business') THEN
        ALTER TABLE service_type ADD CONSTRAINT fk_service_type_business FOREIGN KEY (business_id) REFERENCES businesses (id);
    END IF;
END
$$;

-- -------------------------------------------------------------------------------------
-- 7. Helpful tenant-scoped indexes
-- -------------------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS ix_barbers_business      ON barbers (business_id);
CREATE INDEX IF NOT EXISTS ix_schedules_business    ON schedules (business_id, barber_id, date);
CREATE INDEX IF NOT EXISTS ix_bookings_business     ON bookings (business_id);
CREATE INDEX IF NOT EXISTS ix_service_type_business ON service_type (business_id);

COMMIT;
