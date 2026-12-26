-- The order of tasks: a task can only be worked on once its prerequisites (other tasks of the same aircraft) are done.
-- Deleting either task removes the link. Row level security: V4.53 (PostgreSQL).
CREATE TABLE maintenance_task_prerequisite (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    task_id character varying(36) NOT NULL,
    prerequisite_id character varying(36) NOT NULL,
    CONSTRAINT maintenance_task_prerequisite_pkey PRIMARY KEY (id),
    CONSTRAINT uk_maintenance_task_prerequisite UNIQUE (task_id, prerequisite_id),
    CONSTRAINT ck_maintenance_task_prerequisite_other CHECK (task_id <> prerequisite_id),
    CONSTRAINT fk_maintenance_task_prerequisite_task FOREIGN KEY (task_id) REFERENCES maintenance_task(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_task_prerequisite_prerequisite FOREIGN KEY (prerequisite_id) REFERENCES maintenance_task(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_task_prerequisite_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_task_prerequisite_prerequisite ON maintenance_task_prerequisite (prerequisite_id);
CREATE INDEX idx_maintenance_task_prerequisite_tenant ON maintenance_task_prerequisite (tenant_id);
