-- Data as production has it at the reference point (V3.43), loaded before migrating up in MigrationRollbackPostgresTest.
-- Extend it with the tables a new migration touches.
INSERT INTO auth_user (id, version, username, password, display_name) VALUES
    ('u-admin', 0, 'admin@club.de', 'admin@club.de', 'Ada Admin'),
    ('u-member', 0, 'member@club.de', 'member@club.de', 'Max Member'),
    -- registered locally (BCrypt hash)
    ('u-local', 0, 'local@club.de', '$2a$10$Q1IgxolRTprePVQ14YA/rOy53I.6/KcWJbYgP98DH21KlogBlKmKi', 'Lea Local'),
    ('u-gone', 0, '0000@deleted.invalid', '$2a$10$Q1IgxolRTprePVQ14YA/rOy53I.6/KcWJbYgP98DH21KlogBlKmKi', 'Gone');
UPDATE auth_user SET deleted_at = TIMESTAMP '2026-01-01 10:00:00' WHERE id = 'u-gone';

INSERT INTO auth_user_roles (user_id, role_id) VALUES
    ('u-admin', '00000000-0000-0000-0000-000000000002'),
    ('u-admin', '00000000-0000-0000-0000-000000000001'),
    ('u-member', '00000000-0000-0000-0000-000000000001'),
    ('u-local', '00000000-0000-0000-0000-000000000001');

INSERT INTO auth_user_permissions (user_id, permission) VALUES ('u-member', 'PERMISSION_MAINTENANCE_MANAGE');

-- Members, a winch training and a retired rope: columns with a point in time that had no time zone (V3.47)
INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES
    ('p-instructor', 0, 'Max', 'Member', 'member@club.de', '1980-05-01'),
    ('p-student', 0, 'Sina', 'Student', 'student@club.de', '2008-02-29');
INSERT INTO participant_winch_role (id, version, participant_id, role, granted_by_id, granted_at, launch_offset, day_offset, totals_set_at, totals_set_by_id) VALUES
    ('wr-instructor', 0, 'p-instructor', 'WINCH_INSTRUCTOR', 'u-admin', TIMESTAMP '2026-03-29 01:30:00', 0, 0, NULL, NULL),
    ('wr-student', 0, 'p-student', 'WINCH_STUDENT', 'u-admin', TIMESTAMP '2026-07-01 22:15:30.123456', 20, 2, TIMESTAMP '2026-07-02 08:00:00', 'u-admin');
INSERT INTO winch_day (id, version, day_date) VALUES ('wd-1', 0, '2026-07-04');
INSERT INTO winch_training (id, version, day_id, instructor_id, instructor_name, student_id, launches, created_by_id, created_at, updated_by_id, updated_at) VALUES
    ('wt-1', 0, 'wd-1', 'p-instructor', 'Max Member', 'p-student', 7, 'u-member', TIMESTAMP '2026-07-04 09:00:00', 'u-admin', TIMESTAMP '2026-07-04 10:00:00');
INSERT INTO winch_rope (id, version, name, position, active, retirement_key) VALUES ('rope-old', 0, 'Seil 1', 0, false, 'rope-old');
INSERT INTO winch_rope_retirement (id, version, rope_id, rope_name, used_to, days, launches, retired_at, retired_by_id) VALUES
    ('rr-1', 0, 'rope-old', 'Seil 1', '2026-07-04', 1, 7, TIMESTAMP '2026-07-04 18:00:00', 'u-admin');

-- A plan with its history (V3.48); plans stored at 22:00 or 23:00 of the day before are in testV3_48_...
INSERT INTO plan (id, version, name, description, date_from, date_until, published) VALUES
    ('plan-1', 0, 'Erstes Halbjahr', NULL, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-06-30 00:00:00', true);
INSERT INTO revinfo (rev, revtstmp) VALUES (1000, 1767225600000);
INSERT INTO plan_aud (id, rev, revtype, name, date_from, date_until) VALUES
    ('plan-1', 1000, 0, 'Erstes Halbjahr', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-06-30 00:00:00');

-- Entries of the bug list (V4.2): by a member with account (the e-mail addresses differ in case), by one without account
-- and by a member removed since; notifications of the club and of the bug list (V4.1)
UPDATE participant SET email = 'Member@Club.de' WHERE id = 'p-instructor';
INSERT INTO request (id, version, headline, description, type, status, participant_id, author_name, created_at) VALUES
    ('r-member', 0, 'Knopf fehlt', 'Text', 'BUG', 'OPEN', 'p-instructor', NULL, TIMESTAMP '2026-05-01 10:00:00'),
    ('r-without-account', 0, 'Dunkelmodus', 'Text', 'FEATURE', 'OPEN', 'p-student', NULL, TIMESTAMP '2026-05-02 10:00:00'),
    ('r-removed', 0, 'Alt', 'Text', 'BUG', 'CLOSED', NULL, 'Fort, Fritz', TIMESTAMP '2026-05-03 10:00:00');
INSERT INTO maintenance_aircraft (id, version, aircraft_type, registration, category, created_at) VALUES
    ('a-1', 0, 'ASK 21', 'D-1234', 'AIRCRAFT', TIMESTAMP '2026-05-01 10:00:00');
INSERT INTO maintenance_defect (id, version, aircraft_id, title, priority, status, reported_by_id, reported_at) VALUES
    ('d-1', 0, 'a-1', 'Haube klemmt', 'NORMAL', 'OPEN', 'u-member', TIMESTAMP '2026-05-01 10:00:00');
INSERT INTO user_notification (id, version, user_id, type, defect_id, request_id, created_at) VALUES
    ('n-defect', 0, 'u-member', 'DEFECT_ASSIGNED', 'd-1', NULL, TIMESTAMP '2026-05-01 10:00:00'),
    ('n-request', 0, 'u-admin', 'REQUEST_CREATED', NULL, 'r-member', TIMESTAMP '2026-05-01 10:00:00');
