-- Rollback of V4.7__membership_password_and_pending.sql: with one club the password of the account is the only one.
-- Members who never signed in stay users where Vereinsflieger signs them in. Without it the former version would refuse
-- their registration, as the account exists: there the unused accounts are closed like deleted ones.
-- Refuses (the message is in the error) once a second club exists: its data has no place in the old schema.
SELECT CAST(CASE WHEN (SELECT count(*) FROM tenant) > 1 THEN 'Rollback refused: there is more than one club' ELSE '0' END AS integer);

CREATE TEMPORARY TABLE unused_account AS
SELECT m.id AS membership_id, m.user_id FROM tenant_membership m JOIN auth_user u ON u.id = m.user_id
WHERE m.pending AND m.deleted_at IS NULL AND NOT u.super_admin AND u.totp_secret IS NULL
  AND NOT EXISTS (SELECT 1 FROM tenant_membership_role r WHERE r.membership_id = m.id AND r.role = 'ROLE_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM common_settings s WHERE s.setting_key = 'vf_api_key');

DELETE FROM tenant_membership_permission WHERE membership_id IN (SELECT membership_id FROM unused_account);
DELETE FROM tenant_membership_role WHERE membership_id IN (SELECT membership_id FROM unused_account);
UPDATE tenant_membership SET deleted_at = now() WHERE id IN (SELECT membership_id FROM unused_account);
UPDATE auth_user SET username = replace(id, '-', '') || '@deleted.invalid', deleted_at = now()
WHERE id IN (SELECT user_id FROM unused_account);

DROP TABLE unused_account;

ALTER TABLE tenant_membership DROP COLUMN pending;
ALTER TABLE tenant_membership DROP COLUMN password;

DELETE FROM flyway_schema_history WHERE version = '4.7';
