-- The order of templates: the tasks created from them on a board wait for each other in this order (V4.52). Deleting either
-- template removes the link, tasks keep their order. Row level security: V4.55 (PostgreSQL).
CREATE TABLE maintenance_template_prerequisite (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    template_id character varying(36) NOT NULL,
    prerequisite_id character varying(36) NOT NULL,
    CONSTRAINT maintenance_template_prerequisite_pkey PRIMARY KEY (id),
    CONSTRAINT uk_maintenance_template_prerequisite UNIQUE (template_id, prerequisite_id),
    CONSTRAINT ck_maintenance_template_prerequisite_other CHECK (template_id <> prerequisite_id),
    CONSTRAINT fk_maintenance_template_prerequisite_template FOREIGN KEY (template_id) REFERENCES maintenance_template(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_template_prerequisite_prerequisite FOREIGN KEY (prerequisite_id) REFERENCES maintenance_template(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_template_prerequisite_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_template_prerequisite_prerequisite ON maintenance_template_prerequisite (prerequisite_id);
CREATE INDEX idx_maintenance_template_prerequisite_tenant ON maintenance_template_prerequisite (tenant_id);
