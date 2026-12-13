-- Rollback of V4.3__tenant_membership.sql: roles, rights, kiosk PINs and names go back to the accounts.
-- Refuses (the message is in the error) once a second club exists: its data has no place in the old schema.
SELECT CAST(CASE WHEN (SELECT count(*) FROM tenant) > 1 THEN 'Rollback refused: there is more than one club' ELSE '0' END AS integer);

DELETE FROM auth_user_roles;
DELETE FROM auth_user_permissions;

INSERT INTO auth_user_roles (user_id, role_id)
SELECT m.user_id, r.id FROM tenant_membership m
JOIN tenant_membership_role mr ON mr.membership_id = m.id
JOIN auth_role r ON r.name = mr.role;

INSERT INTO auth_user_roles (user_id, role_id)
SELECT u.id, r.id FROM auth_user u JOIN auth_role r ON r.name = 'ROLE_SUPER_ADMIN' WHERE u.super_admin;

INSERT INTO auth_user_permissions (user_id, permission)
SELECT m.user_id, p.permission FROM tenant_membership m JOIN tenant_membership_permission p ON p.membership_id = m.id;

UPDATE auth_user SET
    kiosk_pin = (SELECT m.kiosk_pin FROM tenant_membership m WHERE m.user_id = auth_user.id),
    display_name = (SELECT m.display_name FROM tenant_membership m WHERE m.user_id = auth_user.id);

DROP TABLE tenant_membership_permission;
DROP TABLE tenant_membership_role;
DROP TABLE tenant_membership;
ALTER TABLE auth_user DROP COLUMN super_admin;

DELETE FROM flyway_schema_history WHERE version = '4.3';
