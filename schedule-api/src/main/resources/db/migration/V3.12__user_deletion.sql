-- Deleting users and participants without losing what they recorded.
--
-- Users are never removed from auth_user: deleting one anonymises the row (username replaced, password, PIN, roles,
-- rights and notifications dropped, deleted_at set). Everything referencing the user (checklists, winch book,
-- maintenance ...) keeps pointing at it and shows display_name, the last known participant name.
ALTER TABLE auth_user ADD COLUMN display_name character varying(110);
ALTER TABLE auth_user ADD COLUMN deleted_at timestamp;

UPDATE auth_user SET display_name = (
    SELECT MIN(p.lastname || ', ' || p.firstname) FROM participant p WHERE p.email = auth_user.username);

-- Plan entries and requests keep the name of a removed participant.
ALTER TABLE plan_entry ADD COLUMN participant_name character varying(110);
ALTER TABLE plan_entry DROP CONSTRAINT fk_plan_entry_participant_id;
ALTER TABLE plan_entry ADD CONSTRAINT fk_plan_entry_participant_id FOREIGN KEY (participant_id) REFERENCES participant (id) ON DELETE SET NULL;

ALTER TABLE request ADD COLUMN author_name character varying(110);
ALTER TABLE request DROP CONSTRAINT fk_request_author;
ALTER TABLE request ADD CONSTRAINT fk_request_author FOREIGN KEY (participant_id) REFERENCES participant (id) ON DELETE SET NULL;

-- Availabilities only serve the planning and go with the participant.
ALTER TABLE date_participant_availability DROP CONSTRAINT fk_date_participant_availability_participant_id;
ALTER TABLE date_participant_availability ADD CONSTRAINT fk_date_participant_availability_participant_id FOREIGN KEY (participant_id) REFERENCES participant (id) ON DELETE CASCADE;
