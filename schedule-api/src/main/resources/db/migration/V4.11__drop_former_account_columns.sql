-- The multi-club work is finished (docs/mandantenfaehigkeit-plan.md, phase 8): what was only kept for the way back goes.
-- The API key of Vereinsflieger is only read in the format bound to its club from now on. The application converted it at
-- its first start after V4.4, so a database that skipped that start must not lose its key: refuse (the message is in the error).
SELECT CAST(CASE WHEN EXISTS (SELECT 1 FROM common_settings WHERE setting_key = 'vf_api_key' AND setting_value LIKE 'v1:%')
    THEN 'The Vereinsflieger API key has its former format: start the version of V4.10 (commit a211db4) once, or delete the row vf_api_key of common_settings and enter the key again'
    ELSE '0' END AS integer);
ALTER TABLE common_settings DROP COLUMN legacy_value;

-- roles, rights, PIN and name belong to the membership (V4.3), these have been empty since
DROP TABLE auth_user_roles;
DROP TABLE auth_role;
DROP TABLE auth_user_permissions;
ALTER TABLE auth_user DROP COLUMN kiosk_pin;
ALTER TABLE auth_user DROP COLUMN display_name;

-- a request belongs to the account of its author and keeps the name (V4.2)
ALTER TABLE request DROP CONSTRAINT fk_request_author;
ALTER TABLE request DROP COLUMN participant_id;
