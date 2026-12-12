-- Accounts created by the Vereinsflieger sign in had their e-mail address in the password column instead of a hash. They
-- get a well-formed BCrypt hash nobody knows a password for; real hashes (local registration, admin access) stay.
-- The text is put together from the id of the account (a random UUID) instead of hashing a password, as SQL has no BCrypt
-- on H2 nor on PostgreSQL without extension: 21 characters and 'e' (the 22nd may only be one of . O e u) as salt, 31 as
-- hash. Knowing the id does not help: a password would have to be found that hashes to exactly this value. The rollback
-- recognises these hashes. See docs/mandantenfaehigkeit-plan.md, phase 0.4. Rollback: db/rollback/U3.46__unusable_passwords.sql.
UPDATE auth_user
SET "password" = '$2a$10$'
    || SUBSTRING(RPAD(REPLACE(id, '-', ''), 32, '0') FROM 1 FOR 21) || 'e'
    || SUBSTRING(RPAD(REPLACE(id, '-', ''), 32, '0') FROM 1 FOR 31)
WHERE "password" IS NULL OR "password" NOT LIKE '$2_$%';
