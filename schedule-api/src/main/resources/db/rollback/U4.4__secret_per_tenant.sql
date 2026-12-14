-- Rollback of V4.4__secret_per_tenant.sql: the old code only reads the former format of the encrypted API key.
-- Refuses (the message is in the error) once a second club exists: its data has no place in the old schema.
SELECT CAST(CASE WHEN (SELECT count(*) FROM tenant) > 1 THEN 'Rollback refused: there is more than one club' ELSE '0' END AS integer);

UPDATE common_settings SET setting_value = legacy_value WHERE legacy_value IS NOT NULL;
ALTER TABLE common_settings DROP COLUMN legacy_value;

DELETE FROM flyway_schema_history WHERE version = '4.4';
