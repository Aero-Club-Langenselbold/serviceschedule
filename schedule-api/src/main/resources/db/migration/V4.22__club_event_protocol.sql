-- The minutes and the deletion of events: an ended event is only deleted once its final minutes were saved or waived.
ALTER TABLE club_event ADD COLUMN protocol_saved_at timestamp with time zone;
ALTER TABLE club_event ADD COLUMN protocol_waived_at timestamp with time zone;

-- The votes of the club and how many of them had to be present, kept when the event ends: the member list changes later.
ALTER TABLE club_event ADD COLUMN final_votes int4;
ALTER TABLE club_event ADD COLUMN final_quorum int4;
