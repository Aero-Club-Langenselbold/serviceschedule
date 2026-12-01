-- Launch counter of the winch book: the number of winch launches per rope and day. The total of a rope is
-- launch_offset plus the launches of all days; it is derived, never stored. Maintenance administrators set the total
-- (e.g. 0 to reset it after the rope was replaced): launch_offset becomes the wanted total minus the launches of all
-- days, so it is negative after a reset. Kept apart from winch_rope_day so counting does not change the version of
-- the rope remark.

ALTER TABLE winch_rope ADD COLUMN launch_offset int4 DEFAULT 0 NOT NULL;

CREATE TABLE winch_launch_count (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    day_id character varying(36) NOT NULL,
    rope_id character varying(36) NOT NULL,
    launches int4 NOT NULL,
    updated_by_id character varying(36),
    updated_at timestamp with time zone,
    CONSTRAINT winch_launch_count_pkey PRIMARY KEY (id),
    CONSTRAINT winch_launch_count_unique UNIQUE (day_id, rope_id),
    CONSTRAINT winch_launch_count_launches_check CHECK (launches > 0),
    CONSTRAINT fk_winch_launch_count_day FOREIGN KEY (day_id) REFERENCES winch_day (id) ON DELETE CASCADE,
    CONSTRAINT fk_winch_launch_count_rope FOREIGN KEY (rope_id) REFERENCES winch_rope (id) ON DELETE RESTRICT,
    CONSTRAINT fk_winch_launch_count_updated_by FOREIGN KEY (updated_by_id) REFERENCES auth_user (id) ON DELETE SET NULL
);

CREATE INDEX idx_winch_launch_count_rope ON winch_launch_count (rope_id);
