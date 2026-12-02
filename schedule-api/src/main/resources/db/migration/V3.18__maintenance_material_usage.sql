-- Material of the inventory used for a kanban task or a defect. Every member records material on tasks and defects
-- they work on; the person who recorded a line and maintenance administrators change or remove it. Like the material
-- of the logbook, name and unit are kept, so a line still reads after its item was deleted; quantity is the number of
-- units of items counted as COUNT (booked out of the stock) and empty for items counted as LEVEL.

CREATE TABLE maintenance_material_usage (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    task_id character varying(36),
    defect_id character varying(36),
    item_id character varying(36),
    item_name character varying(255) NOT NULL,
    unit character varying(30),
    quantity int4,
    used_by_id character varying(36),
    used_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT maintenance_material_usage_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_material_usage_quantity CHECK (quantity IS NULL OR quantity > 0),
    CONSTRAINT maintenance_material_usage_owner CHECK ((task_id IS NOT NULL AND defect_id IS NULL) OR (task_id IS NULL AND defect_id IS NOT NULL)),
    CONSTRAINT fk_maintenance_material_usage_task FOREIGN KEY (task_id) REFERENCES maintenance_task (id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_material_usage_defect FOREIGN KEY (defect_id) REFERENCES maintenance_defect (id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_material_usage_item FOREIGN KEY (item_id) REFERENCES maintenance_inventory_item (id) ON DELETE SET NULL,
    CONSTRAINT fk_maintenance_material_usage_used_by FOREIGN KEY (used_by_id) REFERENCES auth_user (id) ON DELETE SET NULL
);

CREATE INDEX idx_maintenance_material_usage_task ON maintenance_material_usage (task_id);
CREATE INDEX idx_maintenance_material_usage_defect ON maintenance_material_usage (defect_id);
CREATE INDEX idx_maintenance_material_usage_item ON maintenance_material_usage (item_id);

-- Material booked out of (or back into) the stock by tasks and defects.
ALTER TABLE maintenance_inventory_history DROP CONSTRAINT maintenance_inventory_history_action;
ALTER TABLE maintenance_inventory_history ADD CONSTRAINT maintenance_inventory_history_action
    CHECK (action IN ('CREATED', 'UPDATED', 'COUNTED', 'LOGBOOK_CONSUMED', 'LOGBOOK_RETURNED',
        'TASK_CONSUMED', 'TASK_RETURNED', 'DEFECT_CONSUMED', 'DEFECT_RETURNED'));

-- Material recorded on a defect shows up in its activity log.
ALTER TABLE maintenance_defect_event DROP CONSTRAINT maintenance_defect_event_action;
ALTER TABLE maintenance_defect_event ADD CONSTRAINT maintenance_defect_event_action
    CHECK (action IN ('REPORTED', 'UPDATED', 'COMMENTED', 'STARTED', 'DONE', 'REJECTED', 'REOPENED',
        'ASSIGNED', 'UNASSIGNED', 'SIGNED', 'UNSIGNED', 'LOGBOOK_LINKED', 'LOGBOOK_UNLINKED',
        'MATERIAL_ADDED', 'MATERIAL_CHANGED', 'MATERIAL_REMOVED'));
