-- Data only the state of the tenancy work writes, loaded by scripts/rollback-check.sh after migrating up and before
-- the rollback. Extend it with what a new migration makes possible.

-- V3.44: a member becomes super administrator
INSERT INTO auth_user_roles (user_id, role_id) VALUES ('u-member', '00000000-0000-0000-0000-000000000006');

-- V3.45: the administrator has an admin access, an open link for the member who became super administrator
UPDATE auth_user SET totp_secret = 'v1:encrypted', totp_last_step = 59000000 WHERE id = 'u-admin';
INSERT INTO tenant_invitation (id, version, user_id, purpose, token_hash, created_by_id, created_at, expires_at) VALUES
    ('inv-1', 0, 'u-member', 'ADMIN_SETUP', 'hash-1', 'u-admin', now(), now());

-- V3.47: points in time written with any offset
UPDATE participant_winch_role SET totals_set_at = TIMESTAMP WITH TIME ZONE '2026-12-01 10:00:00+05' WHERE id = 'wr-student';

-- V3.48: a plan with plain days
INSERT INTO plan (id, version, name, date_from, date_until, published) VALUES ('plan-new', 0, 'Zweites Halbjahr', '2026-07-01', '2026-10-31', true);

-- V4.1: a notification names the club
INSERT INTO user_notification (id, version, user_id, type, defect_id, created_at, tenant_id) VALUES
    ('n-new', 0, 'u-admin', 'DEFECT_ASSIGNED', 'd-1', now(), '7e0a0000-0000-4000-8000-000000000001');

-- V4.2: a request of an account, without link to the member
INSERT INTO request (id, version, headline, description, author_user_id, author_name, tenant_id) VALUES
    ('r-new', 0, 'Neu', 'Text', 'u-member', 'Member, Max', '7e0a0000-0000-4000-8000-000000000001');
