-- New defects assigned to nobody are reported to the maintenance administrators.
ALTER TABLE user_notification DROP CONSTRAINT user_notification_type;
ALTER TABLE user_notification ADD CONSTRAINT user_notification_type
    CHECK (type IN ('DEFECT_ASSIGNED', 'DEFECT_REPORTED', 'CHECKLIST_SUBMITTED', 'REQUEST_CREATED', 'REQUEST_STATUS_CHANGED', 'EVENT_PUBLISHED', 'EVENT_POLL_OPENED',
                    'EVENT_DELETION_DUE', 'EVENT_PROTOCOL_MISSING', 'EVENT_NOT_ENDED'));
