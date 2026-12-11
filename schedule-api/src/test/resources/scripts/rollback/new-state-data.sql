-- Data only the state of the tenancy work writes, loaded by scripts/rollback-check.sh after migrating up and before
-- the rollback. Extend it with what a new migration makes possible.

-- V3.44: a member becomes super administrator
INSERT INTO auth_user_roles (user_id, role_id) VALUES ('u-member', '00000000-0000-0000-0000-000000000006');
