-- Events have no draft any more: an event is planned (members see it) from the moment it is saved.
-- Former drafts become planned events; their members get no notification of them.
UPDATE club_event SET status = 'PLANNED' WHERE status = 'DRAFT';
ALTER TABLE club_event DROP CONSTRAINT club_event_status_check;
ALTER TABLE club_event ADD CONSTRAINT club_event_status_check CHECK (status IN ('PLANNED', 'RUNNING', 'ENDED'));
ALTER TABLE club_event ALTER COLUMN status SET DEFAULT 'PLANNED';
