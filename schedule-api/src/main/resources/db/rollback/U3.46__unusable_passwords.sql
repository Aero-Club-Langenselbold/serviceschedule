-- Rollback of V3.46__unusable_passwords.sql (never run by Flyway: db/rollback is not a Flyway location).
-- Run with scripts/db-rollback.sh, which dumps the database first and runs it in one transaction.
-- The hashes the migration put together get the e-mail address back. Passwords set meanwhile stay, and so do the random
-- hashes of accounts the Vereinsflieger sign in created since: the state before never checks them while an API key is set
-- and refuses them without one, like the e-mail address.
UPDATE auth_user
SET "password" = username
WHERE "password" = '$2a$10$'
    || SUBSTRING(RPAD(REPLACE(id, '-', ''), 32, '0') FROM 1 FOR 21) || 'e'
    || SUBSTRING(RPAD(REPLACE(id, '-', ''), 32, '0') FROM 1 FOR 31);

DELETE FROM flyway_schema_history WHERE version = '3.46';
