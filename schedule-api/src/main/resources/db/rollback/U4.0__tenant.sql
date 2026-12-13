-- Rollback of V4.0__tenant.sql: drops the clubs with their branding and modules.
-- Refuses (the message is in the error) once a second club exists: its data has no place in the old schema.
SELECT CAST(CASE WHEN (SELECT count(*) FROM tenant) > 1 THEN 'Rollback refused: there is more than one club' ELSE '0' END AS integer);

DROP TABLE tenant_module;
DROP TABLE tenant_branding;
DROP TABLE tenant;

DELETE FROM flyway_schema_history WHERE version = '4.0';
