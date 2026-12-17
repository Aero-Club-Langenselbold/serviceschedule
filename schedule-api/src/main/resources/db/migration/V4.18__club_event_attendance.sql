-- Joining and attendance (docs/veranstaltungen-plan.md, phase 3). Row level security: V4.19 (PostgreSQL).
-- join_code: readable, event administrators show it again and again; gone once the event has ended.
ALTER TABLE club_event ADD COLUMN join_code character varying(8);
ALTER TABLE club_event ADD CONSTRAINT club_event_join_code_unique UNIQUE (tenant_id, join_code);
-- who casts the common vote of the youth
ALTER TABLE club_event ADD COLUMN youth_representative_id character varying(36);
ALTER TABLE club_event ADD CONSTRAINT fk_club_event_youth_representative FOREIGN KEY (youth_representative_id) REFERENCES participant(id) ON DELETE SET NULL;
CREATE INDEX idx_club_event_youth_representative ON club_event (youth_representative_id);

-- Who takes or took part. Name, status and right to vote are kept as they were, also when the member is deleted.
CREATE TABLE club_event_attendee (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    event_id character varying(36) NOT NULL,
    participant_id character varying(36),
    name character varying(102) NOT NULL,
    member_status character varying(50),
    voting_reason character varying(15) NOT NULL,
    eligible_from date,
    joined_at timestamp with time zone NOT NULL,
    self_joined boolean NOT NULL,
    added_by_id character varying(36),
    left_at timestamp with time zone,
    CONSTRAINT club_event_attendee_pkey PRIMARY KEY (id),
    CONSTRAINT club_event_attendee_unique UNIQUE (event_id, participant_id),
    CONSTRAINT club_event_attendee_reason_check CHECK (voting_reason IN ('ELIGIBLE', 'YOUTH', 'STATUS', 'NO_ENTRY_DATE', 'WAITING')),
    CONSTRAINT fk_club_event_attendee_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_attendee_event FOREIGN KEY (event_id) REFERENCES club_event(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_attendee_participant FOREIGN KEY (participant_id) REFERENCES participant(id) ON DELETE SET NULL,
    CONSTRAINT fk_club_event_attendee_added_by FOREIGN KEY (added_by_id) REFERENCES auth_user(id) ON DELETE SET NULL
);
CREATE INDEX idx_club_event_attendee_tenant ON club_event_attendee (tenant_id);
CREATE INDEX idx_club_event_attendee_participant ON club_event_attendee (participant_id);
