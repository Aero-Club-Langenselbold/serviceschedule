-- Notifications about bug reports and feature requests: administrators hear of new ones, the author of a changed
-- status (kept as it was set, so several changes read as they happened).
ALTER TABLE user_notification ADD COLUMN request_id character varying(36);
ALTER TABLE user_notification ADD COLUMN request_status character varying(15);
ALTER TABLE user_notification ADD CONSTRAINT fk_user_notification_request FOREIGN KEY (request_id) REFERENCES request (id) ON DELETE CASCADE;
ALTER TABLE user_notification ADD CONSTRAINT user_notification_request_status
    CHECK (request_status IS NULL OR request_status IN ('OPEN', 'IN_PROGRESS', 'CLOSED', 'REJECTED'));
ALTER TABLE user_notification DROP CONSTRAINT user_notification_type;
ALTER TABLE user_notification ADD CONSTRAINT user_notification_type
    CHECK (type IN ('DEFECT_ASSIGNED', 'CHECKLIST_SUBMITTED', 'REQUEST_CREATED', 'REQUEST_STATUS_CHANGED'));
CREATE INDEX idx_user_notification_request ON user_notification (request_id);
