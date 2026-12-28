-- The board of an activity uses the tables of the maintenance tasks: a task belongs to an aircraft or to an event, templates
-- and task categories to the equipment or to the events (scope). Each side only ever reads its own ones.
-- Row level security of the new tables: V4.64 (PostgreSQL).
ALTER TABLE maintenance_task ADD COLUMN event_id character varying(36);
ALTER TABLE maintenance_task ADD CONSTRAINT fk_maintenance_task_event FOREIGN KEY (event_id) REFERENCES club_event(id) ON DELETE CASCADE;
CREATE INDEX idx_maintenance_task_event ON maintenance_task (event_id);
ALTER TABLE maintenance_task ALTER COLUMN aircraft_id DROP NOT NULL;
ALTER TABLE maintenance_task ALTER COLUMN skill_level DROP NOT NULL;
ALTER TABLE maintenance_task ADD CONSTRAINT maintenance_task_board_check CHECK (
    (aircraft_id IS NOT NULL AND event_id IS NULL AND skill_level IS NOT NULL)
    OR (aircraft_id IS NULL AND event_id IS NOT NULL AND skill_level IS NULL AND workshop_slot_id IS NULL AND defect_id IS NULL AND signed_at IS NULL));

-- Organizers who take care of a task of an event.
CREATE TABLE maintenance_task_assignee (
    task_id character varying(36) NOT NULL,
    user_id character varying(36) NOT NULL,
    tenant_id character varying(36) NOT NULL,
    CONSTRAINT maintenance_task_assignee_pkey PRIMARY KEY (task_id, user_id),
    CONSTRAINT fk_maintenance_task_assignee_task FOREIGN KEY (task_id) REFERENCES maintenance_task(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_task_assignee_user FOREIGN KEY (user_id) REFERENCES auth_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_task_assignee_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_task_assignee_user ON maintenance_task_assignee (user_id);
CREATE INDEX idx_maintenance_task_assignee_tenant ON maintenance_task_assignee (tenant_id);

ALTER TABLE maintenance_template ADD COLUMN scope character varying(10) DEFAULT 'EQUIPMENT' NOT NULL;
ALTER TABLE maintenance_template ALTER COLUMN category DROP NOT NULL;
ALTER TABLE maintenance_template ALTER COLUMN skill_level DROP NOT NULL;
ALTER TABLE maintenance_template ADD CONSTRAINT maintenance_template_scope_check CHECK (
    (scope = 'EQUIPMENT' AND category IS NOT NULL AND skill_level IS NOT NULL) OR (scope = 'EVENT' AND category IS NULL AND skill_level IS NULL));

-- The types of activities a template is for; none = every type.
CREATE TABLE maintenance_template_event_type (
    template_id character varying(36) NOT NULL,
    type_id character varying(36) NOT NULL,
    tenant_id character varying(36) NOT NULL,
    CONSTRAINT maintenance_template_event_type_pkey PRIMARY KEY (template_id, type_id),
    CONSTRAINT fk_maintenance_template_event_type_template FOREIGN KEY (template_id) REFERENCES maintenance_template(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_template_event_type_type FOREIGN KEY (type_id) REFERENCES club_event_type(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_template_event_type_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_template_event_type_type ON maintenance_template_event_type (type_id);
CREATE INDEX idx_maintenance_template_event_type_tenant ON maintenance_template_event_type (tenant_id);

ALTER TABLE maintenance_task_category ADD COLUMN scope character varying(10) DEFAULT 'EQUIPMENT' NOT NULL;
ALTER TABLE maintenance_task_category ADD CONSTRAINT maintenance_task_category_scope_check CHECK (scope IN ('EQUIPMENT', 'EVENT'));
ALTER TABLE maintenance_task_category DROP CONSTRAINT maintenance_task_category_name_unique;
ALTER TABLE maintenance_task_category ADD CONSTRAINT maintenance_task_category_name_unique UNIQUE (tenant_id, scope, name);

-- Invitations, new organizers, cancelled activities and assigned tasks.
ALTER TABLE user_notification ADD COLUMN task_id character varying(36);
ALTER TABLE user_notification ADD CONSTRAINT fk_user_notification_task FOREIGN KEY (task_id) REFERENCES maintenance_task(id) ON DELETE CASCADE;
CREATE INDEX idx_user_notification_task ON user_notification (task_id);
ALTER TABLE user_notification DROP CONSTRAINT user_notification_type;
ALTER TABLE user_notification ADD CONSTRAINT user_notification_type
    CHECK (type IN ('DEFECT_ASSIGNED', 'DEFECT_REPORTED', 'CHECKLIST_SUBMITTED', 'REQUEST_CREATED', 'REQUEST_STATUS_CHANGED', 'EVENT_PUBLISHED', 'EVENT_POLL_OPENED',
                    'EVENT_DELETION_DUE', 'EVENT_PROTOCOL_MISSING', 'EVENT_NOT_ENDED', 'EVENT_INVITED', 'EVENT_ORGANIZER_ADDED', 'EVENT_CANCELLED', 'EVENT_TASK_ASSIGNED'));
