-- Super administrators (ROLE_SUPER_ADMIN): a platform wide role of the account, apart from the administrators of the
-- club (ROLE_ADMIN). Every administrator of today becomes a super administrator too (see docs/mandantenfaehigkeit-plan.md,
-- phase 0). Rollback: db/rollback/U3.44__super_admin.sql.
ALTER TABLE auth_role DROP CONSTRAINT auth_role_name_check;
ALTER TABLE auth_role ADD CONSTRAINT auth_role_name_check CHECK (name IN ('ROLE_USER', 'ROLE_ADMIN', 'ROLE_SUPER_ADMIN'));

INSERT INTO auth_role (id, name) VALUES ('00000000-0000-0000-0000-000000000006', 'ROLE_SUPER_ADMIN');

INSERT INTO auth_user_roles (user_id, role_id)
SELECT DISTINCT ur.user_id, '00000000-0000-0000-0000-000000000006'
FROM auth_user_roles ur
JOIN auth_role r ON r.id = ur.role_id
JOIN auth_user u ON u.id = ur.user_id
WHERE r.name = 'ROLE_ADMIN' AND u.deleted_at IS NULL;
