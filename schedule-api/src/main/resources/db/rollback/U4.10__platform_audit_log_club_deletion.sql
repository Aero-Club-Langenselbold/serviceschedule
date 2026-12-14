-- Rollback of V4.10__platform_audit_log_club_deletion.sql: the former version does not know the actions, these entries go
-- (the dump of before still has them).
-- Refuses (the message is in the error) once a second club exists: its data has no place in the old schema.
SELECT CAST(CASE WHEN (SELECT count(*) FROM tenant) > 1 THEN 'Rollback refused: there is more than one club' ELSE '0' END AS integer);

DELETE FROM platform_audit_log WHERE action IN ('CLUB_DELETION_PLANNED', 'CLUB_DELETION_CANCELLED', 'CLUB_DELETED');

ALTER TABLE platform_audit_log DROP CONSTRAINT platform_audit_log_action_check;
ALTER TABLE platform_audit_log ADD CONSTRAINT platform_audit_log_action_check CHECK (action IN ('CLUB_CREATED', 'CLUB_RENAMED', 'CLUB_DISABLED', 'CLUB_ENABLED',
    'ADMIN_INVITED', 'SUPER_ADMIN_GRANTED', 'SUPER_ADMIN_REVOKED', 'CLUB_ENTERED', 'CLUB_LEFT', 'CLUB_REQUEST', 'MODULES_CHANGED', 'RIGHT_REVOKED'));

DELETE FROM flyway_schema_history WHERE version = '4.10';
