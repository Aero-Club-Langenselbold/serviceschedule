-- The operating direction the winch driver set for the day ("Betriebsrichtung"). For the positions of the ropes it goes
-- before the one of the flight director (flight_ops_event). The name is kept when the direction is removed from the settings.
ALTER TABLE winch_day ADD COLUMN direction_id character varying(36);
ALTER TABLE winch_day ADD COLUMN direction_name character varying(20);
ALTER TABLE winch_day ADD COLUMN direction_set_by_id character varying(36);
ALTER TABLE winch_day ADD COLUMN direction_set_at timestamp with time zone;
ALTER TABLE winch_day ADD CONSTRAINT fk_winch_day_direction FOREIGN KEY (direction_id) REFERENCES operations_direction(id) ON DELETE SET NULL;
ALTER TABLE winch_day ADD CONSTRAINT fk_winch_day_direction_set_by FOREIGN KEY (direction_set_by_id) REFERENCES auth_user(id) ON DELETE SET NULL;
CREATE INDEX idx_winch_day_direction ON winch_day (direction_id);
