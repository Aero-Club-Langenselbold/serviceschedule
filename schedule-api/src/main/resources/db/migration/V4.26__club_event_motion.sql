-- Motions of an event (Anträge): a title, optionally a text, a link and an uploaded file, and who brought them in. A poll
-- may refer to one. Row level security: V4.27 (PostgreSQL).
-- file_name, content_type, size_bytes: the uploaded file, its content in club_event_motion_file.
CREATE TABLE club_event_motion (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    event_id character varying(36) NOT NULL,
    position integer NOT NULL,
    title character varying(300) NOT NULL,
    description character varying(5000),
    url character varying(2000),
    file_name character varying(255),
    content_type character varying(100),
    size_bytes bigint,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT club_event_motion_pkey PRIMARY KEY (id),
    CONSTRAINT club_event_motion_file_check CHECK ((content_type IS NULL) = (size_bytes IS NULL)),
    CONSTRAINT fk_club_event_motion_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_motion_event FOREIGN KEY (event_id) REFERENCES club_event(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_motion_tenant ON club_event_motion (tenant_id);
CREATE INDEX idx_club_event_motion_event ON club_event_motion (event_id);

-- Who brought it in: a member (the name is kept when the member is deleted) or only a name, e.g. "Vorstand".
CREATE TABLE club_event_motion_mover (
    tenant_id character varying(36) NOT NULL,
    motion_id character varying(36) NOT NULL,
    position integer NOT NULL,
    participant_id character varying(36),
    name character varying(150) NOT NULL,
    CONSTRAINT club_event_motion_mover_pkey PRIMARY KEY (motion_id, position),
    CONSTRAINT fk_club_event_motion_mover_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_motion_mover_motion FOREIGN KEY (motion_id) REFERENCES club_event_motion(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_motion_mover_participant FOREIGN KEY (participant_id) REFERENCES participant(id) ON DELETE SET NULL
);
CREATE INDEX idx_club_event_motion_mover_tenant ON club_event_motion_mover (tenant_id);
CREATE INDEX idx_club_event_motion_mover_participant ON club_event_motion_mover (participant_id);

CREATE TABLE club_event_motion_file (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    motion_id character varying(36) NOT NULL,
    data bytea NOT NULL,
    CONSTRAINT club_event_motion_file_pkey PRIMARY KEY (id),
    CONSTRAINT club_event_motion_file_motion_unique UNIQUE (motion_id),
    CONSTRAINT fk_club_event_motion_file_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_motion_file_motion FOREIGN KEY (motion_id) REFERENCES club_event_motion(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_motion_file_tenant ON club_event_motion_file (tenant_id);

-- The motion a poll decides on; deleting a motion is refused while an opened poll refers to it.
ALTER TABLE club_event_poll ADD COLUMN motion_id character varying(36);
ALTER TABLE club_event_poll ADD CONSTRAINT fk_club_event_poll_motion FOREIGN KEY (motion_id) REFERENCES club_event_motion(id) ON DELETE SET NULL;
CREATE INDEX idx_club_event_poll_motion ON club_event_poll (motion_id);
