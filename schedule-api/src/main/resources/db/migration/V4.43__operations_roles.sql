-- Flight directors (Betriebsleiter) and flight instructors (Fluglehrer) are members holding one of the services chosen
-- for the role in the operations settings, like the winch drivers (winch_book_setting.winch_driver_service_id); the
-- import of Vereinsflieger gives the services of the same name as the functions. Flight directors run the flight
-- operations, flight instructors approve checklists and read their archive. operations_setting holds the further
-- operations settings of the club (one row each). Row level security: V4.44 (PostgreSQL).
CREATE TABLE operations_setting (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    rope_positions_follow_direction boolean DEFAULT false NOT NULL,
    CONSTRAINT operations_setting_pkey PRIMARY KEY (id),
    CONSTRAINT operations_setting_tenant_unique UNIQUE (tenant_id),
    CONSTRAINT fk_operations_setting_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);

CREATE TABLE operations_role_service (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    role character varying(30) NOT NULL,
    service_id character varying(36) NOT NULL,
    CONSTRAINT operations_role_service_pkey PRIMARY KEY (id),
    CONSTRAINT operations_role_service_role CHECK (role IN ('FLIGHT_DIRECTOR', 'FLIGHT_INSTRUCTOR')),
    CONSTRAINT operations_role_service_unique UNIQUE (tenant_id, role, service_id),
    CONSTRAINT fk_operations_role_service_service FOREIGN KEY (service_id) REFERENCES service(id) ON DELETE CASCADE,
    CONSTRAINT fk_operations_role_service_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_operations_role_service_service ON operations_role_service (service_id);

-- every club has its row (new clubs: db/template/new-club.sql)
INSERT INTO operations_setting (id, version, tenant_id) SELECT 'os-' || SUBSTRING(id, 4, 33), 0, id FROM tenant;
