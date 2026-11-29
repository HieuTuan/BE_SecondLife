-- V113: System Admin Terms of Service Management, Versioning, Scheduled Publication, Audience Scoping & Immutable Audit

-- 1. Extend policy_versions table
ALTER TABLE policy_versions
    ADD COLUMN IF NOT EXISTS audience VARCHAR(30) NOT NULL DEFAULT 'ALL_USERS',
    ADD COLUMN IF NOT EXISTS language VARCHAR(10) NOT NULL DEFAULT 'vi',
    ADD COLUMN IF NOT EXISTS mandatory_acceptance BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS change_summary TEXT,
    ADD COLUMN IF NOT EXISTS created_by UUID REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS updated_by UUID REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS published_by UUID REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS archived_by UUID REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS archived_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS scheduled_by UUID REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS scheduled_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS lock_version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE policy_versions DROP CONSTRAINT IF EXISTS chk_policy_versions_type;
ALTER TABLE policy_versions
    ADD CONSTRAINT chk_policy_versions_type CHECK (
        policy_type IN ('TERMS_OF_SERVICE', 'SELLER_TERMS', 'BUYER_TERMS', 'INSPECTOR_TERMS', 'PRIVACY_POLICY')
    );

ALTER TABLE policy_versions DROP CONSTRAINT IF EXISTS chk_policy_versions_audience;
ALTER TABLE policy_versions
    ADD CONSTRAINT chk_policy_versions_audience CHECK (
        audience IN ('ALL_USERS', 'BUYER', 'SELLER', 'INSPECTOR', 'INSPECTION_CENTER', 'STAFF')
    );

ALTER TABLE policy_versions DROP CONSTRAINT IF EXISTS chk_policy_versions_status;
ALTER TABLE policy_versions
    ADD CONSTRAINT chk_policy_versions_status CHECK (
        status IN ('DRAFT', 'SCHEDULED', 'ACTIVE', 'SUPERSEDED', 'ARCHIVED')
    );

ALTER TABLE policy_versions DROP CONSTRAINT IF EXISTS uq_policy_versions_type_version;
DROP INDEX IF EXISTS uq_policy_versions_active_type;

ALTER TABLE policy_versions DROP CONSTRAINT IF EXISTS uq_policy_versions_scope_version;
ALTER TABLE policy_versions
    ADD CONSTRAINT uq_policy_versions_scope_version UNIQUE (policy_type, audience, language, version);

CREATE UNIQUE INDEX IF NOT EXISTS uq_policy_versions_active_scope
    ON policy_versions (policy_type, audience, language)
    WHERE status = 'ACTIVE';

CREATE INDEX IF NOT EXISTS idx_policy_versions_scheduled_due
    ON policy_versions (status, effective_at)
    WHERE status = 'SCHEDULED';

CREATE OR REPLACE FUNCTION prevent_published_policy_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.status IN ('ACTIVE', 'SUPERSEDED', 'ARCHIVED') THEN
            RAISE EXCEPTION 'Published policy versions cannot be deleted';
        END IF;
        RETURN OLD;
    END IF;

    IF OLD.status IN ('ACTIVE', 'SUPERSEDED', 'ARCHIVED') THEN
        IF NEW.policy_type IS DISTINCT FROM OLD.policy_type
           OR NEW.audience IS DISTINCT FROM OLD.audience
           OR NEW.language IS DISTINCT FROM OLD.language
           OR NEW.version IS DISTINCT FROM OLD.version
           OR NEW.title IS DISTINCT FROM OLD.title
           OR NEW.content_markdown IS DISTINCT FROM OLD.content_markdown
           OR NEW.content_hash IS DISTINCT FROM OLD.content_hash
           OR NEW.published_at IS DISTINCT FROM OLD.published_at
           OR NEW.published_by IS DISTINCT FROM OLD.published_by
           OR NEW.requires_reacceptance IS DISTINCT FROM OLD.requires_reacceptance
           OR NEW.mandatory_acceptance IS DISTINCT FROM OLD.mandatory_acceptance
           OR NEW.change_summary IS DISTINCT FROM OLD.change_summary
           OR NEW.created_by IS DISTINCT FROM OLD.created_by THEN
            RAISE EXCEPTION 'Published policy content and metadata are immutable';
        END IF;

        IF OLD.status IN ('SUPERSEDED', 'ARCHIVED') AND NEW.status IS DISTINCT FROM OLD.status THEN
            RAISE EXCEPTION 'Superseded or archived policy versions cannot change status';
        END IF;

        IF OLD.status = 'ACTIVE'
           AND NEW.status IS DISTINCT FROM OLD.status
           AND NEW.status NOT IN ('SUPERSEDED', 'ARCHIVED') THEN
            RAISE EXCEPTION 'Active policy versions may only transition to SUPERSEDED or ARCHIVED';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

-- 2. Extend user_policy_acceptances & user_policy_acceptance_events
ALTER TABLE user_policy_acceptances
    ADD COLUMN IF NOT EXISTS accepted_roles VARCHAR(255),
    ADD COLUMN IF NOT EXISTS locale VARCHAR(10) NOT NULL DEFAULT 'vi',
    ADD COLUMN IF NOT EXISTS content_hash VARCHAR(64);

ALTER TABLE user_policy_acceptances DROP CONSTRAINT IF EXISTS chk_user_policy_acceptance_context;
ALTER TABLE user_policy_acceptances
    ADD CONSTRAINT chk_user_policy_acceptance_context CHECK (
        context IN ('REGISTER', 'LOGIN', 'GOOGLE_LOGIN', 'POLICY_UPDATE', 'SELLER_ONBOARDING')
    );

UPDATE user_policy_acceptances a
SET content_hash = pv.content_hash
FROM policy_versions pv
WHERE a.policy_version_id = pv.id
  AND a.content_hash IS NULL;

ALTER TABLE user_policy_acceptance_events
    ADD COLUMN IF NOT EXISTS accepted_roles VARCHAR(255),
    ADD COLUMN IF NOT EXISTS locale VARCHAR(10) NOT NULL DEFAULT 'vi',
    ADD COLUMN IF NOT EXISTS content_hash VARCHAR(64);

ALTER TABLE user_policy_acceptance_events DROP CONSTRAINT IF EXISTS chk_user_policy_event_context;
ALTER TABLE user_policy_acceptance_events
    ADD CONSTRAINT chk_user_policy_event_context CHECK (
        context IN ('REGISTER', 'LOGIN', 'GOOGLE_LOGIN', 'POLICY_UPDATE', 'SELLER_ONBOARDING')
    );

DROP TRIGGER IF EXISTS trg_user_policy_acceptance_events_immutable ON user_policy_acceptance_events;

UPDATE user_policy_acceptance_events e
SET content_hash = pv.content_hash
FROM policy_versions pv
WHERE e.policy_version_id = pv.id
  AND e.content_hash IS NULL;

CREATE OR REPLACE FUNCTION prevent_policy_acceptance_event_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'User policy acceptance events are strictly append-only and immutable';
END;
$$;

CREATE TRIGGER trg_user_policy_acceptance_events_immutable
    BEFORE UPDATE OR DELETE ON user_policy_acceptance_events
    FOR EACH ROW
    EXECUTE FUNCTION prevent_policy_acceptance_event_mutation();

CREATE OR REPLACE FUNCTION prevent_policy_acceptance_tamper()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'User policy acceptances cannot be deleted';
    END IF;

    IF NEW.user_id IS DISTINCT FROM OLD.user_id
       OR NEW.policy_version_id IS DISTINCT FROM OLD.policy_version_id
       OR NEW.first_accepted_at IS DISTINCT FROM OLD.first_accepted_at
       OR (OLD.content_hash IS NOT NULL AND NEW.content_hash IS DISTINCT FROM OLD.content_hash) THEN
        RAISE EXCEPTION 'User policy acceptance core proof fields are immutable';
    END IF;

    RETURN NEW;
END;
$$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_trigger
        WHERE tgrelid = 'user_policy_acceptances'::regclass
          AND tgname = 'trg_user_policy_acceptances_no_delete_or_tamper'
    ) THEN
        CREATE TRIGGER trg_user_policy_acceptances_no_delete_or_tamper
            BEFORE UPDATE OR DELETE ON user_policy_acceptances
            FOR EACH ROW
            EXECUTE FUNCTION prevent_policy_acceptance_tamper();
    END IF;
END;
$$;

-- 3. Immutable policy_version_audits table
CREATE TABLE IF NOT EXISTS policy_version_audits (
    id UUID PRIMARY KEY,
    policy_version_id UUID NOT NULL,
    policy_type VARCHAR(50) NOT NULL,
    version VARCHAR(50) NOT NULL,
    action VARCHAR(40) NOT NULL,
    actor_id UUID REFERENCES users(id),
    old_metadata TEXT,
    new_metadata TEXT,
    reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_policy_version_audits_version_created
    ON policy_version_audits (policy_version_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_policy_version_audits_created
    ON policy_version_audits (created_at DESC);

CREATE OR REPLACE FUNCTION prevent_policy_version_audit_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Policy version audit logs are immutable';
END;
$$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_trigger
        WHERE tgrelid = 'policy_version_audits'::regclass
          AND tgname = 'trg_policy_version_audits_immutable'
    ) THEN
        CREATE TRIGGER trg_policy_version_audits_immutable
            BEFORE UPDATE OR DELETE ON policy_version_audits
            FOR EACH ROW
            EXECUTE FUNCTION prevent_policy_version_audit_mutation();
    END IF;
END;
$$;
