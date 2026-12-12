-- Rollback of V3.47__instants_with_time_zone.sql (never run by Flyway: db/rollback is not a Flyway location).
-- Run with scripts/db-rollback.sh, which dumps the database first and runs it in one transaction.
-- The state before reads the wall clock time of the server, UTC in production.
ALTER TABLE auth_user ALTER COLUMN deleted_at TYPE timestamp USING deleted_at AT TIME ZONE 'UTC';
ALTER TABLE participant_winch_role ALTER COLUMN granted_at TYPE timestamp USING granted_at AT TIME ZONE 'UTC';
ALTER TABLE participant_winch_role ALTER COLUMN totals_set_at TYPE timestamp USING totals_set_at AT TIME ZONE 'UTC';
ALTER TABLE winch_training ALTER COLUMN created_at TYPE timestamp USING created_at AT TIME ZONE 'UTC';
ALTER TABLE winch_training ALTER COLUMN updated_at TYPE timestamp USING updated_at AT TIME ZONE 'UTC';
ALTER TABLE winch_rope_retirement ALTER COLUMN retired_at TYPE timestamp USING retired_at AT TIME ZONE 'UTC';

DELETE FROM flyway_schema_history WHERE version = '3.47';
