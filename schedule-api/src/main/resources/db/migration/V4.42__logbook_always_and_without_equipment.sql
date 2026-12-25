-- The logbook is no module any more: every club that uses equipment or operations (MAINTENANCE, DEFECTS, CHECKLISTS,
-- WINCH) has it, and what writes into it (winch book, defects, records of changes) always does. Entries no longer need
-- equipment: incidents without equipment (kind INCIDENT) are written by hand, the flight operations write theirs.
DELETE FROM tenant_module WHERE module = 'LOGBOOK';
ALTER TABLE tenant_module DROP CONSTRAINT tenant_module_check;
ALTER TABLE tenant_module ADD CONSTRAINT tenant_module_check CHECK (module IN ('SCHEDULE', 'MAINTENANCE', 'DEFECTS', 'INVENTORY', 'CHECKLISTS', 'WINCH',
    'EVENTS', 'ALARM', 'ACHIEVEMENTS', 'STATISTICS'));

ALTER TABLE maintenance_logbook_entry ALTER COLUMN aircraft_id DROP NOT NULL;

ALTER TABLE maintenance_logbook_entry DROP CONSTRAINT maintenance_logbook_entry_kind;
ALTER TABLE maintenance_logbook_entry ADD CONSTRAINT maintenance_logbook_entry_kind CHECK (kind IN ('REPAIR', 'MAINTENANCE', 'WINCH_BOOK', 'CHANGE', 'INCIDENT'));

CREATE INDEX idx_maintenance_logbook_entry_date ON maintenance_logbook_entry (tenant_id, entry_date);
