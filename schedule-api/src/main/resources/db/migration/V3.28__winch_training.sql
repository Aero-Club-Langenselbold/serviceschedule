-- Winch training: members can be winch instructors (Windenausbilder, also need the service "Windenfahrer") and winch
-- students (Windenschüler). Only operations and member administrators grant or revoke these roles.
CREATE TABLE participant_winch_role (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    participant_id character varying(36) NOT NULL,
    role character varying(20) NOT NULL,
    granted_by_id character varying(36),
    granted_at timestamp NOT NULL,
    CONSTRAINT participant_winch_role_pkey PRIMARY KEY (id),
    CONSTRAINT participant_winch_role_unique UNIQUE (participant_id, role),
    CONSTRAINT participant_winch_role_role_check CHECK (role IN ('WINCH_INSTRUCTOR', 'WINCH_STUDENT')),
    CONSTRAINT fk_participant_winch_role_participant FOREIGN KEY (participant_id) REFERENCES participant(id) ON DELETE CASCADE,
    CONSTRAINT fk_participant_winch_role_granted_by FOREIGN KEY (granted_by_id) REFERENCES auth_user(id) ON DELETE SET NULL
);

-- A student at the side of an instructor on a day of the winch book, with the launches ("Schlepps") the student made.
-- Removed with the day, with the student and when the student role is revoked; the instructor's name is kept.
CREATE TABLE winch_training (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    day_id character varying(36) NOT NULL,
    instructor_id character varying(36),
    instructor_name character varying(101) NOT NULL,
    student_id character varying(36) NOT NULL,
    launches int4 NOT NULL,
    created_by_id character varying(36),
    created_at timestamp NOT NULL,
    updated_by_id character varying(36),
    updated_at timestamp,
    CONSTRAINT winch_training_pkey PRIMARY KEY (id),
    CONSTRAINT winch_training_unique UNIQUE (day_id, instructor_id, student_id),
    CONSTRAINT winch_training_launches_check CHECK (launches > 0 AND launches <= 999),
    CONSTRAINT fk_winch_training_day FOREIGN KEY (day_id) REFERENCES winch_day(id) ON DELETE CASCADE,
    CONSTRAINT fk_winch_training_instructor FOREIGN KEY (instructor_id) REFERENCES participant(id) ON DELETE SET NULL,
    CONSTRAINT fk_winch_training_student FOREIGN KEY (student_id) REFERENCES participant(id) ON DELETE CASCADE,
    CONSTRAINT fk_winch_training_created_by FOREIGN KEY (created_by_id) REFERENCES auth_user(id) ON DELETE SET NULL,
    CONSTRAINT fk_winch_training_updated_by FOREIGN KEY (updated_by_id) REFERENCES auth_user(id) ON DELETE SET NULL
);
CREATE INDEX idx_winch_training_student ON winch_training (student_id);
CREATE INDEX idx_winch_training_instructor ON winch_training (instructor_id);
