-- The Vereinsflieger API key is encrypted for its club from now on (format v2, see SecretCipher). SQL cannot encrypt, so
-- the application does it at its next start (VFApiKeyStore#bindToClub). legacy_value keeps the same secret in the former
-- format for the rollback only, it goes when the multi-club work is finished.
-- Rollback: db/rollback/U4.4__secret_per_tenant.sql.
ALTER TABLE common_settings ADD COLUMN legacy_value character varying(255);
