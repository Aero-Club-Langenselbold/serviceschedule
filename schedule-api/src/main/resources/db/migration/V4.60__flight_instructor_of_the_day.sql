-- The flight instructor of the day and a second one (who may give flight orders as well) are events of the flight
-- operations like the direction. An event without instructor: nobody any more. The name is kept as it was.
ALTER TABLE flight_ops_event ADD COLUMN instructor_id character varying(36);
ALTER TABLE flight_ops_event ADD COLUMN instructor_name character varying(200);
ALTER TABLE flight_ops_event ADD CONSTRAINT fk_flight_ops_event_instructor FOREIGN KEY (instructor_id) REFERENCES auth_user(id) ON DELETE SET NULL;
ALTER TABLE flight_ops_event DROP CONSTRAINT flight_ops_event_type;
ALTER TABLE flight_ops_event ADD CONSTRAINT flight_ops_event_type CHECK (type IN ('STARTED', 'DIRECTOR_TAKEN_OVER', 'INSTRUCTOR_SET', 'SECOND_INSTRUCTOR_SET',
    'DIRECTION_SET', 'SECTOR_GRANTED', 'SECTOR_WITHDRAWN', 'CORRECTED', 'ENDED', 'AUTO_ENDED'));

-- The flight instructor a confirmed checklist is assigned to: only they are notified. Without one everybody who approves is.
ALTER TABLE operations_checklist ADD COLUMN instructor_id character varying(36);
ALTER TABLE operations_checklist ADD CONSTRAINT fk_operations_checklist_instructor FOREIGN KEY (instructor_id) REFERENCES auth_user(id) ON DELETE SET NULL;
