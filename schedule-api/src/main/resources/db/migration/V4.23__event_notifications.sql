-- Notifications about events: published ones, opened polls and, for event administrators, what they have to take care of.
ALTER TABLE user_notification ADD COLUMN event_id character varying(36);
ALTER TABLE user_notification ADD CONSTRAINT fk_user_notification_event FOREIGN KEY (event_id) REFERENCES club_event (id) ON DELETE CASCADE;
CREATE INDEX idx_user_notification_event ON user_notification (event_id);
ALTER TABLE user_notification ADD COLUMN poll_id character varying(36);
ALTER TABLE user_notification ADD CONSTRAINT fk_user_notification_poll FOREIGN KEY (poll_id) REFERENCES club_event_poll (id) ON DELETE CASCADE;
CREATE INDEX idx_user_notification_poll ON user_notification (poll_id);

ALTER TABLE user_notification DROP CONSTRAINT user_notification_type;
ALTER TABLE user_notification ADD CONSTRAINT user_notification_type
    CHECK (type IN ('DEFECT_ASSIGNED', 'CHECKLIST_SUBMITTED', 'REQUEST_CREATED', 'REQUEST_STATUS_CHANGED', 'EVENT_PUBLISHED', 'EVENT_POLL_OPENED',
                    'EVENT_DELETION_DUE', 'EVENT_PROTOCOL_MISSING', 'EVENT_NOT_ENDED'));

-- The day the event administrators were reminded last, so they are not every night.
ALTER TABLE club_event ADD COLUMN reminded_on date;
