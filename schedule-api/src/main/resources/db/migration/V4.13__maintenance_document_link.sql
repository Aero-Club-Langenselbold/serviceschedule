-- Links (http/https) to documents, e.g. a maintenance manual, with an optional name. A task shows the ones of its template as
-- they are now and may have further ones of its own. Row level security: V4.14 (PostgreSQL).
CREATE TABLE maintenance_template_document (
    template_id character varying(36) NOT NULL,
    position integer NOT NULL,
    title character varying(100),
    url character varying(2048) NOT NULL,
    tenant_id character varying(36) NOT NULL,
    CONSTRAINT pk_maintenance_template_document PRIMARY KEY (template_id, position),
    CONSTRAINT fk_maintenance_template_document_template FOREIGN KEY (template_id) REFERENCES maintenance_template(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_template_document_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_template_document_tenant ON maintenance_template_document (tenant_id);
CREATE TABLE maintenance_task_document (
    task_id character varying(36) NOT NULL,
    position integer NOT NULL,
    title character varying(100),
    url character varying(2048) NOT NULL,
    tenant_id character varying(36) NOT NULL,
    CONSTRAINT pk_maintenance_task_document PRIMARY KEY (task_id, position),
    CONSTRAINT fk_maintenance_task_document_task FOREIGN KEY (task_id) REFERENCES maintenance_task(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_task_document_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_task_document_tenant ON maintenance_task_document (tenant_id);
