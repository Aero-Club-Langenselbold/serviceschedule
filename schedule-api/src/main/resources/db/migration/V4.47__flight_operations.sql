-- The flight operations ("Flugbetrieb"): one day per date and club, kept by flight directors. Everything that happens is an
-- event of flight_ops_event, which is only ever added to (the application role may not change or delete its rows, see
-- ApplicationRole): a mistake is corrected by a new event that refers to the original, both stay. The names of what an
-- event refers to (director, direction, sector) are kept as they were, so the record never changes with the settings.
CREATE TABLE flight_ops_day (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    ops_date date NOT NULL,
    -- whether the operations of the day run (the last of STARTED/ENDED/AUTO_ENDED was STARTED), kept for the job that ends them
    running boolean DEFAULT FALSE NOT NULL,
    CONSTRAINT flight_ops_day_pkey PRIMARY KEY (id),
    CONSTRAINT flight_ops_day_date_unique UNIQUE (tenant_id, ops_date),
    CONSTRAINT fk_flight_ops_day_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_flight_ops_day_running ON flight_ops_day (tenant_id, running);

CREATE TABLE flight_ops_event (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    day_id character varying(36) NOT NULL,
    -- the order of the events of a day
    seq int4 NOT NULL,
    type character varying(30) NOT NULL,
    -- when it happened, as the flight director says, and when it was entered (by the server)
    occurred_at timestamp with time zone NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    -- who entered it; null: the application (e.g. the end of the day)
    recorded_by_id character varying(36),
    recorded_by_name character varying(200),
    director_id character varying(36),
    director_name character varying(200),
    -- ids of the settings without foreign key: the settings may go, the record stays
    direction_id character varying(36),
    direction_name character varying(20),
    sector_id character varying(36),
    sector_name character varying(100),
    lower_altitude int4,
    lower_unit character varying(10),
    upper_altitude int4,
    upper_unit character varying(10),
    -- who granted or withdrew a release (free text)
    contact character varying(200),
    -- the release a withdrawal ends, the event a correction corrects
    refers_to_id character varying(36),
    -- a correction that takes the event back (entered by mistake)
    voided boolean DEFAULT FALSE NOT NULL,
    -- a release withdrawn by ending the operations or the end of the day
    automatic boolean DEFAULT FALSE NOT NULL,
    comment character varying(500),
    CONSTRAINT flight_ops_event_pkey PRIMARY KEY (id),
    CONSTRAINT flight_ops_event_seq_unique UNIQUE (day_id, seq),
    CONSTRAINT flight_ops_event_type CHECK (type IN ('STARTED', 'DIRECTOR_TAKEN_OVER', 'DIRECTION_SET', 'SECTOR_GRANTED', 'SECTOR_WITHDRAWN', 'CORRECTED',
        'ENDED', 'AUTO_ENDED')),
    CONSTRAINT flight_ops_event_lower_unit CHECK (lower_unit IN ('FT_MSL', 'FL')),
    CONSTRAINT flight_ops_event_upper_unit CHECK (upper_unit IN ('FT_MSL', 'FL')),
    CONSTRAINT fk_flight_ops_event_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_flight_ops_event_day FOREIGN KEY (day_id) REFERENCES flight_ops_day(id) ON DELETE CASCADE,
    CONSTRAINT fk_flight_ops_event_recorded_by FOREIGN KEY (recorded_by_id) REFERENCES auth_user(id) ON DELETE SET NULL,
    CONSTRAINT fk_flight_ops_event_director FOREIGN KEY (director_id) REFERENCES auth_user(id) ON DELETE SET NULL,
    CONSTRAINT fk_flight_ops_event_refers_to FOREIGN KEY (refers_to_id) REFERENCES flight_ops_event(id) ON DELETE CASCADE
);
CREATE INDEX idx_flight_ops_event_day ON flight_ops_event (day_id);
CREATE INDEX idx_flight_ops_event_refers_to ON flight_ops_event (refers_to_id);
CREATE INDEX idx_flight_ops_event_tenant ON flight_ops_event (tenant_id);

-- the logbook gets one entry per day, kept up to date by the flight operations
ALTER TABLE maintenance_logbook_entry ADD COLUMN flight_ops_day_id character varying(36);
ALTER TABLE maintenance_logbook_entry ADD CONSTRAINT maintenance_logbook_entry_flight_ops_day_unique UNIQUE (flight_ops_day_id);
ALTER TABLE maintenance_logbook_entry ADD CONSTRAINT fk_maintenance_logbook_entry_flight_ops_day
    FOREIGN KEY (flight_ops_day_id) REFERENCES flight_ops_day (id) ON DELETE CASCADE;
ALTER TABLE maintenance_logbook_entry DROP CONSTRAINT maintenance_logbook_entry_kind;
ALTER TABLE maintenance_logbook_entry ADD CONSTRAINT maintenance_logbook_entry_kind CHECK (kind IN ('REPAIR', 'MAINTENANCE', 'WINCH_BOOK', 'CHANGE', 'INCIDENT',
    'FLIGHT_OPS'));

-- an incident keeps the position its rope lay in ("links")
ALTER TABLE winch_incident ADD COLUMN rope_position_name character varying(50);
