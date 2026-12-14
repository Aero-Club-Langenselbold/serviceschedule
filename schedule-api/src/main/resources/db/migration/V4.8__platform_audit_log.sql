-- What super administrators do on the platform, docs/mandantenfaehigkeit-plan.md, phase 5. Append only. It notes the club
-- without belonging to it (no row level security, like request) and outlives it and the account: both names are kept.
-- Rollback: db/rollback/U4.8__platform_audit_log.sql.
CREATE TABLE platform_audit_log (
    id character varying(36) NOT NULL,
    created_at timestamp with time zone NOT NULL,
    action character varying(30) NOT NULL,
    actor_user_id character varying(36),
    actor_name character varying(50) NOT NULL,
    tenant_id character varying(36),
    tenant_name character varying(100),
    -- what exactly: the new name, the account concerned …
    details character varying(500),
    CONSTRAINT platform_audit_log_pkey PRIMARY KEY (id),
    CONSTRAINT platform_audit_log_action_check CHECK (action IN ('CLUB_CREATED', 'CLUB_RENAMED', 'CLUB_DISABLED', 'CLUB_ENABLED', 'ADMIN_INVITED',
        'SUPER_ADMIN_GRANTED', 'SUPER_ADMIN_REVOKED')),
    CONSTRAINT fk_platform_audit_log_actor FOREIGN KEY (actor_user_id) REFERENCES auth_user (id) ON DELETE SET NULL,
    CONSTRAINT fk_platform_audit_log_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id) ON DELETE SET NULL
);

CREATE INDEX idx_platform_audit_log_created ON platform_audit_log (created_at);
CREATE INDEX idx_platform_audit_log_tenant ON platform_audit_log (tenant_id);
CREATE INDEX idx_platform_audit_log_actor ON platform_audit_log (actor_user_id);
