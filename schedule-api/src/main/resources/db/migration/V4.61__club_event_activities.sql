-- Activities next to the meetings (docs/aktivitaeten-plan.md): fly-in camps, fly-ins, parties … with organizers and
-- registrations. The kind of an event never changes; every existing one is a meeting. The status of an activity follows
-- its dates and is not stored (the column stays PLANNED). Row level security: V4.62 (PostgreSQL).
CREATE TABLE club_event_type (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    name character varying(100) NOT NULL,
    position integer NOT NULL,
    CONSTRAINT club_event_type_pkey PRIMARY KEY (id),
    CONSTRAINT club_event_type_name_unique UNIQUE (tenant_id, name),
    CONSTRAINT fk_club_event_type_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_type_tenant ON club_event_type (tenant_id);

-- every club starts with the same three (new clubs: db/template/new-club.sql); the ids only have to be unique
INSERT INTO club_event_type (id, version, tenant_id, name, position) SELECT 'et0-' || SUBSTRING(id, 5, 32), 0, id, 'Fliegerlager', 0 FROM tenant;
INSERT INTO club_event_type (id, version, tenant_id, name, position) SELECT 'et1-' || SUBSTRING(id, 5, 32), 0, id, 'Fly-In', 1 FROM tenant;
INSERT INTO club_event_type (id, version, tenant_id, name, position) SELECT 'et2-' || SUBSTRING(id, 5, 32), 0, id, 'Fest', 2 FROM tenant;

ALTER TABLE club_event ADD COLUMN kind character varying(10) DEFAULT 'MEETING' NOT NULL;
ALTER TABLE club_event ADD COLUMN type_id character varying(36);
ALTER TABLE club_event ADD COLUMN cancelled_at timestamp with time zone;
ALTER TABLE club_event ADD COLUMN self_registration boolean DEFAULT false NOT NULL;
ALTER TABLE club_event ADD COLUMN registration_until date;
ALTER TABLE club_event ADD COLUMN max_participants integer;
ALTER TABLE club_event ADD CONSTRAINT fk_club_event_type FOREIGN KEY (type_id) REFERENCES club_event_type(id) ON DELETE SET NULL;
ALTER TABLE club_event ADD CONSTRAINT club_event_kind_check CHECK (kind IN ('MEETING', 'ACTIVITY'));
ALTER TABLE club_event ADD CONSTRAINT club_event_max_participants_check CHECK (max_participants IS NULL OR max_participants > 0);
ALTER TABLE club_event ADD CONSTRAINT club_event_meeting_check CHECK (kind <> 'MEETING'
    OR (type_id IS NULL AND cancelled_at IS NULL AND self_registration = FALSE AND registration_until IS NULL AND max_participants IS NULL));
ALTER TABLE club_event ADD CONSTRAINT club_event_activity_check CHECK (kind <> 'ACTIVITY' OR (status = 'PLANNED' AND join_code IS NULL AND quorum_type IS NULL));
CREATE INDEX idx_club_event_type ON club_event (type_id);

-- Accounts that manage a single activity, without any right in the club.
CREATE TABLE club_event_organizer (
    event_id character varying(36) NOT NULL,
    user_id character varying(36) NOT NULL,
    tenant_id character varying(36) NOT NULL,
    CONSTRAINT club_event_organizer_pkey PRIMARY KEY (event_id, user_id),
    CONSTRAINT fk_club_event_organizer_event FOREIGN KEY (event_id) REFERENCES club_event(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_organizer_user FOREIGN KEY (user_id) REFERENCES auth_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_organizer_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_organizer_user ON club_event_organizer (user_id);
CREATE INDEX idx_club_event_organizer_tenant ON club_event_organizer (tenant_id);

-- Who is invited to or takes part in an activity. Not in club_event_attendee: that one is the proof of a meeting.
-- invited_at: null for who registered without invitation. answered_at: null until there is an answer.
CREATE TABLE club_event_registration (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    event_id character varying(36) NOT NULL,
    participant_id character varying(36) NOT NULL,
    status character varying(10) NOT NULL,
    companions integer DEFAULT 0 NOT NULL,
    invited_at timestamp with time zone,
    answered_at timestamp with time zone,
    CONSTRAINT club_event_registration_pkey PRIMARY KEY (id),
    CONSTRAINT club_event_registration_unique UNIQUE (event_id, participant_id),
    CONSTRAINT fk_club_event_registration_event FOREIGN KEY (event_id) REFERENCES club_event(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_registration_participant FOREIGN KEY (participant_id) REFERENCES participant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_registration_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT club_event_registration_status_check CHECK (status IN ('INVITED', 'ACCEPTED', 'MAYBE', 'DECLINED')),
    CONSTRAINT club_event_registration_companions_check CHECK (companions BETWEEN 0 AND 20)
);
CREATE INDEX idx_club_event_registration_participant ON club_event_registration (participant_id);
CREATE INDEX idx_club_event_registration_tenant ON club_event_registration (tenant_id);

-- Days until an activity is deleted, counted from its end or the last change; null: never.
ALTER TABLE club_event_setting ADD COLUMN activity_retention_days integer;
ALTER TABLE club_event_setting ADD CONSTRAINT club_event_setting_activity_retention_check CHECK (activity_retention_days IS NULL OR activity_retention_days BETWEEN 1 AND 3650);
