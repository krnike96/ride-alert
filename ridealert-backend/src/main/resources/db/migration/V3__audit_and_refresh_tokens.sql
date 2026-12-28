-- RideAlert V3: Refresh Tokens & Immutable Security Audit Log

CREATE TABLE refresh_tokens (
    id           UUID         PRIMARY KEY,
    company_id   UUID         NOT NULL REFERENCES companies(id),
    subject_type VARCHAR(20)  NOT NULL,
    subject_id   UUID         NOT NULL,
    token_hash   VARCHAR(255) NOT NULL,
    device_id    UUID         REFERENCES devices(id) ON DELETE SET NULL,
    expires_at   TIMESTAMPTZ  NOT NULL,
    revoked_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT chk_refresh_tokens_subject_type CHECK (subject_type IN ('USER', 'DRIVER'))
);

CREATE INDEX idx_refresh_tokens_subject ON refresh_tokens (subject_type, subject_id) WHERE revoked_at IS NULL;
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);

CREATE TABLE audit_logs (
    id          UUID         PRIMARY KEY,
    company_id  UUID         NOT NULL REFERENCES companies(id),
    actor_type  VARCHAR(20)  NOT NULL,
    actor_id    UUID,
    action      VARCHAR(100) NOT NULL,
    target_type VARCHAR(50),
    target_id   VARCHAR(100),
    metadata    JSONB,
    ip_address  VARCHAR(64),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_audit_logs_actor_type CHECK (actor_type IN ('USER', 'DRIVER', 'SYSTEM'))
);

CREATE INDEX idx_audit_logs_company_created ON audit_logs (company_id, created_at DESC);
CREATE INDEX idx_audit_logs_company_action ON audit_logs (company_id, action, created_at DESC);
