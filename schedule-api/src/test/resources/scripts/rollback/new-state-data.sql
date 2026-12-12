-- Data only the state of the tenancy work writes, loaded by scripts/rollback-check.sh after migrating up and before
-- the rollback. Extend it with what a new migration makes possible.

-- V3.44: a member becomes super administrator
INSERT INTO auth_user_roles (user_id, role_id) VALUES ('u-member', '00000000-0000-0000-0000-000000000006');

-- V3.45: the administrator has an admin access, an open link for the member who became super administrator
UPDATE auth_user SET totp_secret = 'v1:encrypted', totp_last_step = 59000000 WHERE id = 'u-admin';
INSERT INTO tenant_invitation (id, version, user_id, purpose, token_hash, created_by_id, created_at, expires_at) VALUES
    ('inv-1', 0, 'u-member', 'ADMIN_SETUP', 'hash-1', 'u-admin', now(), now());
