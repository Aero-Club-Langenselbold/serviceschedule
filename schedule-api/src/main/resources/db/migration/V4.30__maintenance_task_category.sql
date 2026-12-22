-- Categories of maintenance tasks (e.g. Rumpf, Tragflächen, Anhänger), kept by maintenance administrators. Tasks and
-- templates may name one; a task created from a template takes over the one of the template. Deleting a category
-- only removes it from tasks and templates. Row level security: V4.31 (PostgreSQL).
CREATE TABLE maintenance_task_category (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    name character varying(100) NOT NULL,
    position integer NOT NULL,
    CONSTRAINT maintenance_task_category_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_task_category_name_unique UNIQUE (tenant_id, name),
    CONSTRAINT fk_maintenance_task_category_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_task_category_tenant ON maintenance_task_category (tenant_id);

ALTER TABLE maintenance_task ADD COLUMN task_category_id character varying(36);
ALTER TABLE maintenance_task ADD CONSTRAINT fk_maintenance_task_task_category FOREIGN KEY (task_category_id) REFERENCES maintenance_task_category(id) ON DELETE SET NULL;
CREATE INDEX idx_maintenance_task_task_category ON maintenance_task (task_category_id);

ALTER TABLE maintenance_template ADD COLUMN task_category_id character varying(36);
ALTER TABLE maintenance_template ADD CONSTRAINT fk_maintenance_template_task_category FOREIGN KEY (task_category_id) REFERENCES maintenance_task_category(id) ON DELETE SET NULL;
CREATE INDEX idx_maintenance_template_task_category ON maintenance_template (task_category_id);
