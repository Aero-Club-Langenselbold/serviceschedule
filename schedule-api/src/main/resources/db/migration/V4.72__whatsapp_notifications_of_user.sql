-- Members decide in their personal settings whether notifications also reach them by WhatsApp. For the account, not the
-- membership: who switches it off gets none from any club.
ALTER TABLE auth_user ADD COLUMN whatsapp_notifications boolean DEFAULT true NOT NULL;
