-- Rollback of V3.44__super_admin.sql (never run by Flyway: db/rollback is not a Flyway location).
-- Run with scripts/db-rollback.sh, which dumps the database first and runs it in one transaction.
-- Super administrators granted after the migration lose the role (the state before does not know it); an account that
-- only held ROLE_SUPER_ADMIN gets ROLE_USER, so nobody is left without a role.
INSERT INTO auth_user_roles (user_id, role_id)
SELECT DISTINCT ur.user_id, r_user.id
FROM auth_user_roles ur
JOIN auth_role r ON r.id = ur.role_id AND r.name = 'ROLE_SUPER_ADMIN'
JOIN auth_role r_user ON r_user.name = 'ROLE_USER'
WHERE NOT EXISTS (
    SELECT 1 FROM auth_user_roles other
    JOIN auth_role other_role ON other_role.id = other.role_id
    WHERE other.user_id = ur.user_id AND other_role.name <> 'ROLE_SUPER_ADMIN');

DELETE FROM auth_user_roles WHERE role_id IN (SELECT id FROM auth_role WHERE name = 'ROLE_SUPER_ADMIN');
DELETE FROM auth_role WHERE name = 'ROLE_SUPER_ADMIN';

ALTER TABLE auth_role DROP CONSTRAINT auth_role_name_check;
ALTER TABLE auth_role ADD CONSTRAINT auth_role_name_check CHECK (name IN ('ROLE_USER', 'ROLE_ADMIN'));

DELETE FROM flyway_schema_history WHERE version = '3.44';
