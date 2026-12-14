-- Rollback of V4.8__platform_audit_log.sql: the former version has no platform pages, so the log goes (the dump of before
-- still has it).
-- Refuses (the message is in the error) once a second club exists: its data has no place in the old schema.
SELECT CAST(CASE WHEN (SELECT count(*) FROM tenant) > 1 THEN 'Rollback refused: there is more than one club' ELSE '0' END AS integer);

DROP TABLE platform_audit_log;

DELETE FROM flyway_schema_history WHERE version = '4.8';
