-- The module EVENTS (events of the club: attendance and votes, docs/veranstaltungen-plan.md) and the right to administer
-- it. No club uses it until a super administrator switches it on.
ALTER TABLE tenant_module DROP CONSTRAINT tenant_module_check;
ALTER TABLE tenant_module ADD CONSTRAINT tenant_module_check CHECK (module IN ('SCHEDULE', 'MAINTENANCE', 'DEFECTS', 'INVENTORY', 'LOGBOOK', 'CHECKLISTS', 'WINCH',
    'EVENTS', 'ALARM', 'ACHIEVEMENTS', 'STATISTICS'));

ALTER TABLE tenant_membership_permission DROP CONSTRAINT tenant_membership_permission_check;
ALTER TABLE tenant_membership_permission ADD CONSTRAINT tenant_membership_permission_check CHECK (permission IN (
    'PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_ALARM_MANAGE', 'PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE',
    'PERMISSION_MEMBER_MANAGE', 'PERMISSION_EVENT_MANAGE'));
