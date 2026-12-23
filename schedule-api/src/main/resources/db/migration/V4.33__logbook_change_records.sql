-- Logbook entries written by the application when a record of the equipment is changed or deleted
-- (checklists of the operations, defects, maintenance tasks): kind CHANGE with what happened and the lines of the change.
ALTER TABLE maintenance_logbook_entry DROP CONSTRAINT maintenance_logbook_entry_kind;
ALTER TABLE maintenance_logbook_entry ADD CONSTRAINT maintenance_logbook_entry_kind CHECK (kind IN ('REPAIR', 'MAINTENANCE', 'WINCH_BOOK', 'CHANGE'));

ALTER TABLE maintenance_logbook_entry ADD COLUMN change_action character varying(30);
ALTER TABLE maintenance_logbook_entry ADD COLUMN change_lines text;
ALTER TABLE maintenance_logbook_entry ADD CONSTRAINT maintenance_logbook_entry_change_action CHECK (change_action IN
    ('CHECKLIST_CHANGED', 'CHECKLIST_DELETED', 'CHECKLIST_DISCARDED', 'DEFECT_DELETED', 'TASK_DELETED'));
ALTER TABLE maintenance_logbook_entry ADD CONSTRAINT maintenance_logbook_entry_change CHECK (
    (kind = 'CHANGE' AND change_action IS NOT NULL) OR (kind <> 'CHANGE' AND change_action IS NULL AND change_lines IS NULL));
