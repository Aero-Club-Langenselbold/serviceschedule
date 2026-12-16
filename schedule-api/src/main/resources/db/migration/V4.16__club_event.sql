-- Events of the club (module EVENTS, docs/veranstaltungen-plan.md, phase 2) and the settings of the module.
-- starts_at and ends_at are wall clock times of the club, everything else points in time. Row level security: V4.17 (PostgreSQL).
CREATE TABLE club_event (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    name character varying(150) NOT NULL,
    description character varying(5000),
    starts_at timestamp without time zone NOT NULL,
    ends_at timestamp without time zone,
    location character varying(200),
    status character varying(10) DEFAULT 'DRAFT' NOT NULL,
    join_mode character varying(10) DEFAULT 'CODE' NOT NULL,
    quorum_type character varying(10),
    quorum_value integer,
    chairperson character varying(150),
    minute_taker character varying(150),
    convocation character varying(500),
    duly_convened boolean DEFAULT false NOT NULL,
    agenda_announced boolean DEFAULT false NOT NULL,
    proceedings character varying(10000),
    started_at timestamp with time zone,
    ended_at timestamp with time zone,
    last_activity_at timestamp with time zone NOT NULL,
    CONSTRAINT club_event_pkey PRIMARY KEY (id),
    CONSTRAINT fk_club_event_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT club_event_status_check CHECK (status IN ('DRAFT', 'PLANNED', 'RUNNING', 'ENDED')),
    CONSTRAINT club_event_join_mode_check CHECK (join_mode IN ('CODE', 'LIST')),
    CONSTRAINT club_event_end_check CHECK (ends_at IS NULL OR ends_at > starts_at),
    CONSTRAINT club_event_quorum_check CHECK ((quorum_type IS NULL AND quorum_value IS NULL)
        OR (quorum_type = 'COUNT' AND quorum_value IS NOT NULL AND quorum_value >= 1)
        OR (quorum_type = 'PERCENT' AND quorum_value IS NOT NULL AND quorum_value BETWEEN 1 AND 100))
);
CREATE INDEX idx_club_event_tenant ON club_event (tenant_id, starts_at);

-- One row per club once it saves the settings; without one the defaults of ClubEventSetting apply.
CREATE TABLE club_event_setting (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    retention_days integer,
    waiting_months integer DEFAULT 0 NOT NULL,
    youth_age integer,
    youth_vote character varying(10) DEFAULT 'JOINT' NOT NULL,
    privacy_url character varying(2048),
    CONSTRAINT club_event_setting_pkey PRIMARY KEY (id),
    CONSTRAINT club_event_setting_tenant_unique UNIQUE (tenant_id),
    CONSTRAINT fk_club_event_setting_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT club_event_setting_retention_check CHECK (retention_days IS NULL OR retention_days BETWEEN 1 AND 3650),
    CONSTRAINT club_event_setting_waiting_check CHECK (waiting_months BETWEEN 0 AND 120),
    CONSTRAINT club_event_setting_youth_age_check CHECK (youth_age IS NULL OR youth_age BETWEEN 1 AND 99),
    CONSTRAINT club_event_setting_youth_vote_check CHECK (youth_vote IN ('JOINT', 'NONE'))
);

-- The member statuses with the right to vote, compared like member_status.name. None at first: the bylaws decide.
CREATE TABLE club_event_voting_status (
    setting_id character varying(36) NOT NULL,
    name character varying(50) NOT NULL,
    tenant_id character varying(36) NOT NULL,
    CONSTRAINT club_event_voting_status_pkey PRIMARY KEY (setting_id, name),
    CONSTRAINT fk_club_event_voting_status_setting FOREIGN KEY (setting_id) REFERENCES club_event_setting(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_voting_status_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_voting_status_tenant ON club_event_voting_status (tenant_id);
