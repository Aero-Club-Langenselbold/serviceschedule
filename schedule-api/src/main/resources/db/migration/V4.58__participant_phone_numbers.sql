-- Phone numbers of the members, spelled as in Vereinsflieger; the mobile number also gets the notifications by WhatsApp.
ALTER TABLE participant ADD COLUMN mobile_number character varying(50);
ALTER TABLE participant ADD COLUMN phone_number character varying(50);
