-- Rollback of V3.45__admin_login.sql (never run by Flyway: db/rollback is not a Flyway location).
-- Run with scripts/db-rollback.sh, which dumps the database first and runs it in one transaction.
-- The state before knows neither the admin sign in nor its links: TOTP secrets and links are dropped (administrators set
-- their access up again after migrating up once more). Passwords set meanwhile stay in auth_user.password: the old
-- code never checks them while a Vereinsflieger API key is set, without one they are the password of the local sign in.
DROP TABLE tenant_invitation;

ALTER TABLE auth_user DROP COLUMN totp_last_step;
ALTER TABLE auth_user DROP COLUMN totp_secret;

DELETE FROM flyway_schema_history WHERE version = '3.45';
