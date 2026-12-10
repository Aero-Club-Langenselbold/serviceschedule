-- Winch students taken over from an earlier system, or not active for a long time: operations and member
-- administrators set the totals of a student (launches and days). Like the launch total of a rope only a correction is
-- stored: total = offset + what the winch book holds, so a reset to 0 makes the offsets negative and the entries of the
-- winch book stay. Only used on rows of the role WINCH_STUDENT; revoking the role deletes the row and with it the offsets.
ALTER TABLE participant_winch_role ADD COLUMN launch_offset int4 DEFAULT 0 NOT NULL;
ALTER TABLE participant_winch_role ADD COLUMN day_offset int4 DEFAULT 0 NOT NULL;
ALTER TABLE participant_winch_role ADD COLUMN totals_set_at timestamp;
ALTER TABLE participant_winch_role ADD COLUMN totals_set_by_id character varying(36);
ALTER TABLE participant_winch_role ADD CONSTRAINT fk_participant_winch_role_totals_set_by FOREIGN KEY (totals_set_by_id) REFERENCES auth_user(id) ON DELETE SET NULL;
