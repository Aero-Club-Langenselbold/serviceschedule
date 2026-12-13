-- Clubs (tenants) of the installation, see docs/mandantenfaehigkeit-plan.md, phase 1. The existing data belongs to the
-- Aero-Club Langenselbold, whose fixed id is also CurrentTenant.LANGENSELBOLD in the code.
-- Rollback: db/rollback/U4.0__tenant.sql.
CREATE TABLE tenant (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    -- short name for addresses and the choice of the club: lower case letters, digits and dashes
    slug character varying(50) NOT NULL,
    name character varying(100) NOT NULL,
    short_name character varying(30) NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE' NOT NULL,
    -- DELETION_PENDING: when the club is deleted for good
    deletion_due_at timestamp with time zone,
    CONSTRAINT tenant_pkey PRIMARY KEY (id),
    CONSTRAINT tenant_slug_unique UNIQUE (slug),
    CONSTRAINT tenant_status_check CHECK (status IN ('ACTIVE', 'DISABLED', 'DELETION_PENDING')),
    CONSTRAINT tenant_deletion_check CHECK ((status = 'DELETION_PENDING' AND deletion_due_at IS NOT NULL) OR (status <> 'DELETION_PENDING' AND deletion_due_at IS NULL))
);

-- How the application looks for a club; without pictures it shows the ones it is delivered with.
CREATE TABLE tenant_branding (
    tenant_id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    logo bytea,
    logo_content_type character varying(100),
    favicon bytea,
    favicon_content_type character varying(100),
    -- a fixed palette, so the contrasts are right
    primary_color character varying(20) DEFAULT 'teal' NOT NULL,
    CONSTRAINT tenant_branding_pkey PRIMARY KEY (tenant_id),
    CONSTRAINT fk_tenant_branding_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT tenant_branding_logo_check CHECK ((logo IS NULL) = (logo_content_type IS NULL)),
    CONSTRAINT tenant_branding_favicon_check CHECK ((favicon IS NULL) = (favicon_content_type IS NULL)),
    CONSTRAINT tenant_branding_color_check CHECK (primary_color IN ('red', 'orange', 'green', 'emerald', 'teal', 'cyan', 'sky', 'blue',
        'indigo', 'violet', 'purple', 'fuchsia', 'pink', 'rose'))
);

-- The modules switched on for a club: a row = on.
CREATE TABLE tenant_module (
    tenant_id character varying(36) NOT NULL,
    module character varying(20) NOT NULL,
    CONSTRAINT tenant_module_pkey PRIMARY KEY (tenant_id, module),
    CONSTRAINT fk_tenant_module_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT tenant_module_check CHECK (module IN ('SCHEDULE', 'MAINTENANCE', 'DEFECTS', 'INVENTORY', 'LOGBOOK', 'CHECKLISTS', 'WINCH',
        'ALARM', 'ACHIEVEMENTS', 'STATISTICS'))
);

INSERT INTO tenant (id, slug, name, short_name) VALUES
    ('7e0a0000-0000-4000-8000-000000000001', 'langenselbold', 'Aero-Club Langenselbold', 'Langenselbold');
INSERT INTO tenant_branding (tenant_id) VALUES ('7e0a0000-0000-4000-8000-000000000001');
INSERT INTO tenant_module (tenant_id, module) VALUES
    ('7e0a0000-0000-4000-8000-000000000001', 'SCHEDULE'),
    ('7e0a0000-0000-4000-8000-000000000001', 'MAINTENANCE'),
    ('7e0a0000-0000-4000-8000-000000000001', 'DEFECTS'),
    ('7e0a0000-0000-4000-8000-000000000001', 'INVENTORY'),
    ('7e0a0000-0000-4000-8000-000000000001', 'LOGBOOK'),
    ('7e0a0000-0000-4000-8000-000000000001', 'CHECKLISTS'),
    ('7e0a0000-0000-4000-8000-000000000001', 'WINCH'),
    ('7e0a0000-0000-4000-8000-000000000001', 'ALARM'),
    ('7e0a0000-0000-4000-8000-000000000001', 'ACHIEVEMENTS'),
    ('7e0a0000-0000-4000-8000-000000000001', 'STATISTICS');
