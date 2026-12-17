-- Polls of the events (docs/veranstaltungen-plan.md, phase 4). Row level security: V4.21 (PostgreSQL).

-- outside_until: until then an event administrator had entered the member, who voted outside of the application; polls opened
-- before keep it that way. ever_self_joined: was there with an own device at least once, so the entry is no mistake.
ALTER TABLE club_event_attendee ADD COLUMN outside_until timestamp with time zone;
ALTER TABLE club_event_attendee ADD COLUMN ever_self_joined boolean DEFAULT false NOT NULL;
UPDATE club_event_attendee SET ever_self_joined = self_joined;

-- quorum_votes/quorum_needed: as it was on opening; entitled_votes, external_limit (ballots outside of the application there
-- can be): as it was on closing; ballots, external_ballots: set with the result.
CREATE TABLE club_event_poll (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    event_id character varying(36) NOT NULL,
    position integer NOT NULL,
    question character varying(500) NOT NULL,
    description character varying(2000),
    type character varying(10) NOT NULL,
    answer_type character varying(10) NOT NULL,
    max_choices integer DEFAULT 1 NOT NULL,
    duration_seconds integer,
    status character varying(10) DEFAULT 'DRAFT' NOT NULL,
    youth_vote boolean DEFAULT false NOT NULL,
    quorum_votes integer,
    quorum_needed integer,
    opened_at timestamp with time zone,
    closes_at timestamp with time zone,
    closed_at timestamp with time zone,
    close_reason character varying(15),
    entitled_votes integer,
    external_limit integer,
    external_ballots integer,
    ballots integer,
    result_at timestamp with time zone,
    corrected_at timestamp with time zone,
    CONSTRAINT club_event_poll_pkey PRIMARY KEY (id),
    CONSTRAINT club_event_poll_type_check CHECK (type IN ('PUBLIC', 'ANONYMOUS')),
    CONSTRAINT club_event_poll_answer_type_check CHECK (answer_type IN ('YES_NO', 'CUSTOM')),
    CONSTRAINT club_event_poll_status_check CHECK (status IN ('DRAFT', 'OPEN', 'CLOSED')),
    CONSTRAINT club_event_poll_close_reason_check CHECK (close_reason IN ('MANUAL', 'TIME_LIMIT', 'EVENT_ENDED')),
    CONSTRAINT club_event_poll_max_choices_check CHECK (max_choices BETWEEN 1 AND 20),
    CONSTRAINT club_event_poll_duration_check CHECK (duration_seconds BETWEEN 30 AND 86400),
    CONSTRAINT club_event_poll_opened_check CHECK (status = 'DRAFT' OR opened_at IS NOT NULL),
    CONSTRAINT club_event_poll_closed_check CHECK ((status = 'CLOSED') = (closed_at IS NOT NULL)),
    CONSTRAINT club_event_poll_result_check CHECK (result_at IS NULL OR (status = 'CLOSED' AND ballots IS NOT NULL)),
    CONSTRAINT fk_club_event_poll_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_poll_event FOREIGN KEY (event_id) REFERENCES club_event(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_poll_tenant ON club_event_poll (tenant_id);
CREATE INDEX idx_club_event_poll_event ON club_event_poll (event_id);

-- votes, external_votes: only once the result is established, so nobody sees how a poll is going. External votes of an
-- anonymous poll are not kept apart, as the sum of a few ballots could give somebody away.
CREATE TABLE club_event_poll_option (
    id character varying(36) NOT NULL,
    tenant_id character varying(36) NOT NULL,
    poll_id character varying(36) NOT NULL,
    position integer NOT NULL,
    kind character varying(10) NOT NULL,
    label character varying(200),
    votes integer,
    external_votes integer,
    CONSTRAINT club_event_poll_option_pkey PRIMARY KEY (poll_id, position),
    CONSTRAINT club_event_poll_option_id_unique UNIQUE (id),
    CONSTRAINT club_event_poll_option_kind_check CHECK (kind IN ('YES', 'NO', 'ABSTAIN', 'CUSTOM')),
    CONSTRAINT club_event_poll_option_label_check CHECK ((kind = 'CUSTOM') = (label IS NOT NULL)),
    CONSTRAINT fk_club_event_poll_option_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_poll_option_poll FOREIGN KEY (poll_id) REFERENCES club_event_poll(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_poll_option_tenant ON club_event_poll_option (tenant_id);

-- § 34 BGB: who has no vote in this poll.
CREATE TABLE club_event_poll_exclusion (
    tenant_id character varying(36) NOT NULL,
    poll_id character varying(36) NOT NULL,
    attendee_id character varying(36) NOT NULL,
    CONSTRAINT club_event_poll_exclusion_pkey PRIMARY KEY (poll_id, attendee_id),
    CONSTRAINT fk_club_event_poll_exclusion_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_poll_exclusion_poll FOREIGN KEY (poll_id) REFERENCES club_event_poll(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_poll_exclusion_attendee FOREIGN KEY (attendee_id) REFERENCES club_event_attendee(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_poll_exclusion_tenant ON club_event_poll_exclusion (tenant_id);
CREATE INDEX idx_club_event_poll_exclusion_attendee ON club_event_poll_exclusion (attendee_id);

-- The three tables with votes have no entity (VoteStore). A row for every choice; youth: the common vote of the youth.
CREATE TABLE club_event_public_vote (
    tenant_id character varying(36) NOT NULL,
    poll_id character varying(36) NOT NULL,
    attendee_id character varying(36) NOT NULL,
    youth boolean NOT NULL,
    option_id character varying(36) NOT NULL,
    CONSTRAINT club_event_public_vote_pkey PRIMARY KEY (poll_id, attendee_id, youth, option_id),
    CONSTRAINT fk_club_event_public_vote_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_public_vote_poll FOREIGN KEY (poll_id) REFERENCES club_event_poll(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_public_vote_attendee FOREIGN KEY (attendee_id) REFERENCES club_event_attendee(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_public_vote_option FOREIGN KEY (option_id) REFERENCES club_event_poll_option(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_public_vote_tenant ON club_event_public_vote (tenant_id);
CREATE INDEX idx_club_event_public_vote_attendee ON club_event_public_vote (attendee_id);
CREATE INDEX idx_club_event_public_vote_option ON club_event_public_vote (option_id);

-- Who voted in an anonymous poll, deliberately without time and without any reference to a ballot.
CREATE TABLE club_event_poll_participation (
    tenant_id character varying(36) NOT NULL,
    poll_id character varying(36) NOT NULL,
    attendee_id character varying(36) NOT NULL,
    youth boolean NOT NULL,
    CONSTRAINT club_event_poll_participation_pkey PRIMARY KEY (poll_id, attendee_id, youth),
    CONSTRAINT fk_club_event_poll_participation_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_poll_participation_poll FOREIGN KEY (poll_id) REFERENCES club_event_poll(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_poll_participation_attendee FOREIGN KEY (attendee_id) REFERENCES club_event_attendee(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_poll_participation_tenant ON club_event_poll_participation (tenant_id);
CREATE INDEX idx_club_event_poll_participation_attendee ON club_event_poll_participation (attendee_id);

-- The choices of an anonymous poll: random id, poll and answer, nothing else may ever be added. All rows of a poll are
-- written anew in random order with every vote, so neither order nor transaction id lead to a person.
CREATE TABLE club_event_ballot (
    id character varying(36) NOT NULL,
    tenant_id character varying(36) NOT NULL,
    poll_id character varying(36) NOT NULL,
    option_id character varying(36) NOT NULL,
    CONSTRAINT club_event_ballot_pkey PRIMARY KEY (id),
    CONSTRAINT fk_club_event_ballot_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_ballot_poll FOREIGN KEY (poll_id) REFERENCES club_event_poll(id) ON DELETE CASCADE,
    CONSTRAINT fk_club_event_ballot_option FOREIGN KEY (option_id) REFERENCES club_event_poll_option(id) ON DELETE CASCADE
);
CREATE INDEX idx_club_event_ballot_tenant ON club_event_ballot (tenant_id);
CREATE INDEX idx_club_event_ballot_poll ON club_event_ballot (poll_id);
CREATE INDEX idx_club_event_ballot_option ON club_event_ballot (option_id);
