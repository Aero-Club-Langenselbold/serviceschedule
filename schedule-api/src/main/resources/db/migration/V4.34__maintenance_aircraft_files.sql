-- A photo and a manual (flight manual, operating instructions) of an aircraft or other equipment. The manual is either an
-- uploaded PDF (a row of maintenance_aircraft_file) or a link (maintenance_aircraft.manual_url), never both.
-- Row level security: V4.35 (PostgreSQL).
ALTER TABLE maintenance_aircraft ADD COLUMN manual_url character varying(2000);

-- kind PHOTO or MANUAL, at most one of each per aircraft; a new upload replaces the row (new id), the content is in
-- maintenance_aircraft_file_content so that listing the aircraft never loads files.
CREATE TABLE maintenance_aircraft_file (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    aircraft_id character varying(36) NOT NULL,
    kind character varying(20) NOT NULL,
    file_name character varying(255),
    content_type character varying(100) NOT NULL,
    size_bytes bigint NOT NULL,
    uploaded_at timestamp with time zone NOT NULL,
    CONSTRAINT maintenance_aircraft_file_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_aircraft_file_kind_check CHECK (kind IN ('PHOTO', 'MANUAL')),
    CONSTRAINT maintenance_aircraft_file_unique UNIQUE (aircraft_id, kind),
    CONSTRAINT fk_maintenance_aircraft_file_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_aircraft_file_aircraft FOREIGN KEY (aircraft_id) REFERENCES maintenance_aircraft(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_aircraft_file_tenant ON maintenance_aircraft_file (tenant_id);

CREATE TABLE maintenance_aircraft_file_content (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    file_id character varying(36) NOT NULL,
    data bytea NOT NULL,
    CONSTRAINT maintenance_aircraft_file_content_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_aircraft_file_content_file_unique UNIQUE (file_id),
    CONSTRAINT fk_maintenance_aircraft_file_content_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_aircraft_file_content_file FOREIGN KEY (file_id) REFERENCES maintenance_aircraft_file(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_aircraft_file_content_tenant ON maintenance_aircraft_file_content (tenant_id);
