-- Sign in for administrators independent of Vereinsflieger: e-mail, local password and a time based one-time code (TOTP),
-- set up by the administrators themselves or through a one-time link (see docs/mandantenfaehigkeit-plan.md, phase 0.3).
-- Rollback: db/rollback/U3.45__admin_login.sql.

-- the TOTP secret, encrypted with app.settingsEncryptionKey; set = the account has an admin access
ALTER TABLE auth_user ADD COLUMN totp_secret character varying(255);
-- the 30 second step of the last accepted code: every code works once
ALTER TABLE auth_user ADD COLUMN totp_last_step bigint;

-- One-time links to set up (ADMIN_SETUP) or reset (PASSWORD_RESET) the admin access of an account. Only the SHA-256 of
-- the token is stored, the link is shown once.
CREATE TABLE tenant_invitation (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    user_id character varying(36) NOT NULL,
    purpose character varying(20) NOT NULL,
    token_hash character varying(64) NOT NULL,
    created_by_id character varying(36),
    created_at timestamp with time zone NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    CONSTRAINT tenant_invitation_pkey PRIMARY KEY (id),
    CONSTRAINT tenant_invitation_token UNIQUE (token_hash),
    CONSTRAINT tenant_invitation_purpose CHECK (purpose IN ('ADMIN_SETUP', 'PASSWORD_RESET')),
    CONSTRAINT fk_tenant_invitation_user FOREIGN KEY (user_id) REFERENCES auth_user (id) ON DELETE CASCADE,
    CONSTRAINT fk_tenant_invitation_created_by FOREIGN KEY (created_by_id) REFERENCES auth_user (id) ON DELETE SET NULL
);

CREATE INDEX idx_tenant_invitation_user ON tenant_invitation (user_id);
CREATE INDEX idx_tenant_invitation_created_by ON tenant_invitation (created_by_id);
