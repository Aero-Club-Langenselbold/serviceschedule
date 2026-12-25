-- The operations settings ("Betriebseinstellungen") an operations administrator keeps for the flight operations:
-- operating directions (e.g. "25", "07"), sectors (what a flight director releases), contacts and emergency numbers,
-- documents (manuals, how-tos) and the positions of the winch ropes ("links", "rechts"). The names are copied into
-- what the flight operations record, so removing one never changes what was recorded. Row level security: V4.46.
CREATE TABLE operations_direction (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    name character varying(20) NOT NULL,
    position integer NOT NULL,
    CONSTRAINT operations_direction_pkey PRIMARY KEY (id),
    CONSTRAINT operations_direction_name_unique UNIQUE (tenant_id, name),
    CONSTRAINT fk_operations_direction_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_operations_direction_tenant ON operations_direction (tenant_id);

CREATE TABLE operations_sector (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    name character varying(100) NOT NULL,
    description character varying(500),
    position integer NOT NULL,
    CONSTRAINT operations_sector_pkey PRIMARY KEY (id),
    CONSTRAINT operations_sector_name_unique UNIQUE (tenant_id, name),
    CONSTRAINT fk_operations_sector_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_operations_sector_tenant ON operations_sector (tenant_id);

-- kind CONTACT (e.g. tower, neighbouring airfield) or EMERGENCY (rescue service, police)
CREATE TABLE operations_contact (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    kind character varying(20) NOT NULL,
    name character varying(100) NOT NULL,
    phone character varying(50),
    note character varying(300),
    position integer NOT NULL,
    CONSTRAINT operations_contact_pkey PRIMARY KEY (id),
    CONSTRAINT operations_contact_kind CHECK (kind IN ('CONTACT', 'EMERGENCY')),
    CONSTRAINT fk_operations_contact_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_operations_contact_tenant ON operations_contact (tenant_id);

-- the content is in operations_document_content, so that listing the documents never loads files
CREATE TABLE operations_document (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    title character varying(200) NOT NULL,
    file_name character varying(255),
    content_type character varying(100) NOT NULL,
    size_bytes bigint NOT NULL,
    position integer NOT NULL,
    uploaded_by_id character varying(36),
    uploaded_at timestamp with time zone NOT NULL,
    CONSTRAINT operations_document_pkey PRIMARY KEY (id),
    CONSTRAINT fk_operations_document_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_operations_document_uploaded_by FOREIGN KEY (uploaded_by_id) REFERENCES auth_user(id) ON DELETE SET NULL
);
CREATE INDEX idx_operations_document_tenant ON operations_document (tenant_id);

CREATE TABLE operations_document_content (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    document_id character varying(36) NOT NULL,
    data bytea NOT NULL,
    CONSTRAINT operations_document_content_pkey PRIMARY KEY (id),
    CONSTRAINT operations_document_content_document_unique UNIQUE (document_id),
    CONSTRAINT fk_operations_document_content_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_operations_document_content_document FOREIGN KEY (document_id) REFERENCES operations_document(id) ON DELETE CASCADE
);
CREATE INDEX idx_operations_document_content_tenant ON operations_document_content (tenant_id);

-- Positions of the winch ropes. A rope keeps its identity and name ("Stoffseil"); where it lies depends on the
-- operating direction while operations_setting.rope_positions_follow_direction, else on winch_rope.rope_position_id.
CREATE TABLE winch_rope_position (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    name character varying(50) NOT NULL,
    position integer NOT NULL,
    CONSTRAINT winch_rope_position_pkey PRIMARY KEY (id),
    CONSTRAINT winch_rope_position_name_unique UNIQUE (tenant_id, name),
    CONSTRAINT fk_winch_rope_position_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_winch_rope_position_tenant ON winch_rope_position (tenant_id);

ALTER TABLE winch_rope ADD COLUMN rope_position_id character varying(36);
ALTER TABLE winch_rope ADD CONSTRAINT fk_winch_rope_rope_position FOREIGN KEY (rope_position_id) REFERENCES winch_rope_position(id) ON DELETE SET NULL;
CREATE INDEX idx_winch_rope_rope_position ON winch_rope (rope_position_id);

CREATE TABLE operations_direction_rope (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    direction_id character varying(36) NOT NULL,
    rope_id character varying(36) NOT NULL,
    rope_position_id character varying(36) NOT NULL,
    CONSTRAINT operations_direction_rope_pkey PRIMARY KEY (id),
    CONSTRAINT operations_direction_rope_rope_unique UNIQUE (direction_id, rope_id),
    CONSTRAINT operations_direction_rope_position_unique UNIQUE (direction_id, rope_position_id),
    CONSTRAINT fk_operations_direction_rope_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_operations_direction_rope_direction FOREIGN KEY (direction_id) REFERENCES operations_direction(id) ON DELETE CASCADE,
    CONSTRAINT fk_operations_direction_rope_rope FOREIGN KEY (rope_id) REFERENCES winch_rope(id) ON DELETE CASCADE,
    CONSTRAINT fk_operations_direction_rope_position FOREIGN KEY (rope_position_id) REFERENCES winch_rope_position(id) ON DELETE CASCADE
);
CREATE INDEX idx_operations_direction_rope_tenant ON operations_direction_rope (tenant_id);
CREATE INDEX idx_operations_direction_rope_rope ON operations_direction_rope (rope_id);
CREATE INDEX idx_operations_direction_rope_position ON operations_direction_rope (rope_position_id);
