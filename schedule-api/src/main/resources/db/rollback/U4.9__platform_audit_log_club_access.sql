-- Rollback of V4.9__platform_audit_log_club_access.sql: the former version knows neither the actions nor the columns, these
-- entries go (the dump of before still has them).
-- Refuses (the message is in the error) once a second club exists: its data has no place in the old schema.
SELECT CAST(CASE WHEN (SELECT count(*) FROM tenant) > 1 THEN 'Rollback refused: there is more than one club' ELSE '0' END AS integer);

DELETE FROM platform_audit_log WHERE action IN ('CLUB_ENTERED', 'CLUB_LEFT', 'CLUB_REQUEST', 'MODULES_CHANGED', 'RIGHT_REVOKED');

ALTER TABLE platform_audit_log DROP CONSTRAINT platform_audit_log_action_check;
ALTER TABLE platform_audit_log ADD CONSTRAINT platform_audit_log_action_check CHECK (action IN ('CLUB_CREATED', 'CLUB_RENAMED', 'CLUB_DISABLED', 'CLUB_ENABLED',
    'ADMIN_INVITED', 'SUPER_ADMIN_GRANTED', 'SUPER_ADMIN_REVOKED'));
ALTER TABLE platform_audit_log DROP COLUMN method;
ALTER TABLE platform_audit_log DROP COLUMN path;

DELETE FROM flyway_schema_history WHERE version = '4.9';
