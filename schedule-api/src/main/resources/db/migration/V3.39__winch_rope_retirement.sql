-- Retiring a rope ("Seil ausbuchen"): winch book administrators archive a worn out rope and put a new one with the same
-- name, no launches and no incidents in its place. The old rope stays with all its entries (earlier days of the winch
-- book still show it); its totals are kept as they were at the retirement for the statistics.

-- A retired rope keeps its name, so names are unique among the ropes in use only: retirement_key is '' while the rope
-- is in use and its own id once it is retired (a partial unique index would not run on H2).
ALTER TABLE winch_rope ADD COLUMN retirement_key character varying(36) DEFAULT '' NOT NULL;
ALTER TABLE winch_rope DROP CONSTRAINT winch_rope_name_unique;
ALTER TABLE winch_rope ADD CONSTRAINT winch_rope_name_unique UNIQUE (name, retirement_key);
-- The day the rope was put into service; unknown (null) for the ropes created before, then its first entry counts.
ALTER TABLE winch_rope ADD COLUMN in_service_since date;

CREATE TABLE winch_rope_retirement (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    rope_id character varying(36) NOT NULL,
    successor_id character varying(36),
    rope_name character varying(100) NOT NULL,
    used_from date,
    used_to date NOT NULL,
    days int4 NOT NULL,
    launches int4 NOT NULL,
    comment character varying(500),
    retired_at timestamp NOT NULL,
    retired_by_id character varying(36),
    CONSTRAINT winch_rope_retirement_pkey PRIMARY KEY (id),
    CONSTRAINT winch_rope_retirement_rope_unique UNIQUE (rope_id),
    CONSTRAINT winch_rope_retirement_counts_check CHECK (days >= 0 AND launches >= 0),
    CONSTRAINT fk_winch_rope_retirement_rope FOREIGN KEY (rope_id) REFERENCES winch_rope (id) ON DELETE CASCADE,
    CONSTRAINT fk_winch_rope_retirement_successor FOREIGN KEY (successor_id) REFERENCES winch_rope (id) ON DELETE SET NULL,
    CONSTRAINT fk_winch_rope_retirement_retired_by FOREIGN KEY (retired_by_id) REFERENCES auth_user (id) ON DELETE SET NULL
);
CREATE INDEX idx_winch_rope_retirement_successor ON winch_rope_retirement (successor_id);

-- The incidents of the rope by type at the retirement; the name of the type is kept.
CREATE TABLE winch_rope_retirement_incident (
    retirement_id character varying(36) NOT NULL,
    position int4 NOT NULL,
    type_id character varying(36),
    type_name character varying(100) NOT NULL,
    incidents int4 NOT NULL,
    CONSTRAINT winch_rope_retirement_incident_pkey PRIMARY KEY (retirement_id, position),
    CONSTRAINT winch_rope_retirement_incident_check CHECK (incidents > 0),
    CONSTRAINT fk_winch_rope_retirement_incident_retirement FOREIGN KEY (retirement_id) REFERENCES winch_rope_retirement (id) ON DELETE CASCADE,
    CONSTRAINT fk_winch_rope_retirement_incident_type FOREIGN KEY (type_id) REFERENCES winch_incident_type (id) ON DELETE SET NULL
);
CREATE INDEX idx_winch_rope_retirement_incident_type ON winch_rope_retirement_incident (type_id);
