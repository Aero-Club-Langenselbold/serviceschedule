-- Flight preparation, phase 5: since when a source fails without a success in between, and whether its administrators were told.
ALTER TABLE flight_prep_interface ADD COLUMN failing_since timestamp with time zone;
ALTER TABLE flight_prep_interface ADD COLUMN failure_reported boolean DEFAULT false NOT NULL;
UPDATE flight_prep_interface SET failing_since = last_error_at WHERE last_error IS NOT NULL;

-- STORAGE: the own server lacks the space for the maps.
ALTER TABLE flight_prep_interface DROP CONSTRAINT flight_prep_interface_error_check;
ALTER TABLE flight_prep_interface ADD CONSTRAINT flight_prep_interface_error_check
    CHECK (last_error IN ('NOT_ALLOWED', 'REFUSED', 'RATE_LIMITED', 'UNREACHABLE', 'INVALID', 'STORAGE'));

ALTER TABLE user_notification DROP CONSTRAINT user_notification_type;
ALTER TABLE user_notification ADD CONSTRAINT user_notification_type
    CHECK (type IN ('DEFECT_ASSIGNED', 'DEFECT_REPORTED', 'CHECKLIST_SUBMITTED', 'REQUEST_CREATED', 'REQUEST_STATUS_CHANGED', 'EVENT_PUBLISHED', 'EVENT_POLL_OPENED',
                    'EVENT_DELETION_DUE', 'EVENT_PROTOCOL_MISSING', 'EVENT_NOT_ENDED', 'EVENT_INVITED', 'EVENT_ORGANIZER_ADDED', 'EVENT_CANCELLED', 'EVENT_TASK_ASSIGNED',
                    'FLIGHT_DATA_MISSING'));
