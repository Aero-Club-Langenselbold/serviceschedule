-- Rollback of V3.48__plan_days.sql (never run by Flyway: db/rollback is not a Flyway location).
-- Run with scripts/db-rollback.sh, which dumps the database first and runs it in one transaction.
-- The days become midnight (UTC in production), so the state before shows the same days. Plans that were stored as 22:00
-- or 23:00 of the day before do not get that time back: the state before showed the wrong day for them.
ALTER TABLE plan ALTER COLUMN date_from TYPE timestamp;
ALTER TABLE plan ALTER COLUMN date_until TYPE timestamp;
ALTER TABLE plan_aud ALTER COLUMN date_from TYPE timestamp;
ALTER TABLE plan_aud ALTER COLUMN date_until TYPE timestamp;

DELETE FROM flyway_schema_history WHERE version = '3.48';
