-- Data of the current version, loaded by MigrationDataPostgresTest after migrating data-v3.43.sql. Extend it with the tables
-- and columns a new migration adds, so that deleting a club is tested with them.

-- V4.5: rows without a club get the one of the session
SET app.tenant_id = '7e0a0000-0000-4000-8000-000000000001';

-- V3.44: a member becomes super administrator (a column of the account since V4.3)
UPDATE auth_user SET super_admin = true WHERE id = 'u-member';

-- V3.45: the administrator has an admin access, an open link for the member who became super administrator
UPDATE auth_user SET totp_secret = 'v1:encrypted', totp_last_step = 59000000 WHERE id = 'u-admin';
INSERT INTO tenant_invitation (id, version, user_id, purpose, token_hash, created_by_id, created_at, expires_at) VALUES
    ('inv-1', 0, 'u-member', 'ADMIN_SETUP', 'hash-1', 'u-admin', now(), now());

-- V3.47: points in time written with any offset
UPDATE participant_winch_role SET totals_set_at = TIMESTAMP WITH TIME ZONE '2026-12-01 10:00:00+05' WHERE id = 'wr-student';

-- V3.48: a plan with plain days
INSERT INTO plan (id, version, name, date_from, date_until, published, closed) VALUES ('plan-new', 0, 'Zweites Halbjahr', '2026-07-01', '2026-10-31', true, true);

-- V4.1: a notification names the club
INSERT INTO user_notification (id, version, user_id, type, defect_id, created_at, tenant_id) VALUES
    ('n-new', 0, 'u-admin', 'DEFECT_ASSIGNED', 'd-1', now(), '7e0a0000-0000-4000-8000-000000000001');

-- V4.2: a request of an account, without link to the member
INSERT INTO request (id, version, headline, description, author_user_id, author_name, tenant_id) VALUES
    ('r-new', 0, 'Neu', 'Text', 'u-member', 'Member, Max', '7e0a0000-0000-4000-8000-000000000001');

-- V4.3: an account created since, whose membership has an id of its own, with a right and a kiosk PIN
INSERT INTO auth_user (id, version, username, password) VALUES ('u-new', 0, 'new@club.de', 'x');
INSERT INTO tenant_membership (id, version, user_id, display_name, kiosk_pin) VALUES ('m-new', 0, 'u-new', 'Nina Neu', 'pin');
INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-new', 'ROLE_USER');
INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('m-new', 'PERMISSION_ALARM_MANAGE');

-- V4.4: a secret bound to the club
INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('s-key', 0, 'a_secret', 'v2:bound');

-- V4.6: a comment with the name of its author
INSERT INTO request_comment (id, version, request_id, author_id, author_name, content, created_at) VALUES
    ('c-new', 0, 'r-new', 'u-member', 'Member, Max', 'Text', now());

-- V4.7: a password that only opens the club
UPDATE tenant_membership SET password = 'club-hash' WHERE id = 'm-new';
-- … and a member the club added who never signed in
INSERT INTO auth_user (id, version, username, password) VALUES ('u-pending', 0, 'pending@club.de', 'x');
INSERT INTO tenant_membership (id, version, user_id, display_name, pending) VALUES ('m-pending', 0, 'u-pending', 'Paula Pending', true);
INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-pending', 'ROLE_USER');

-- V4.8: the log of the platform
INSERT INTO platform_audit_log (id, created_at, action, actor_user_id, actor_name, tenant_id, tenant_name, details) VALUES
    ('log-new', now(), 'CLUB_RENAMED', 'u-admin', 'admin@club.de', '7e0a0000-0000-4000-8000-000000000001', 'Aero-Club Langenselbold', 'Alt → Neu');

-- V4.9: what a super administrator did inside the club
INSERT INTO platform_audit_log (id, created_at, action, actor_user_id, actor_name, tenant_id, tenant_name, details, method, path) VALUES
    ('log-request', now(), 'CLUB_REQUEST', 'u-admin', 'admin@club.de', '7e0a0000-0000-4000-8000-000000000001', 'Aero-Club Langenselbold', NULL, 'GET', '/user/page');

-- V4.10: a deletion planned and taken back
INSERT INTO platform_audit_log (id, created_at, action, actor_user_id, actor_name, tenant_id, tenant_name) VALUES
    ('log-planned', now(), 'CLUB_DELETION_PLANNED', 'u-admin', 'admin@club.de', '7e0a0000-0000-4000-8000-000000000001', 'Aero-Club Langenselbold'),
    ('log-cancelled', now(), 'CLUB_DELETION_CANCELLED', 'u-admin', 'admin@club.de', '7e0a0000-0000-4000-8000-000000000001', 'Aero-Club Langenselbold');

-- V4.13: documents of a template and of a task
INSERT INTO maintenance_template (id, version, title, skill_level, category) VALUES ('tpl-doc', 0, 'Rumpf reinigen', 'BEGINNER', 'AIRCRAFT');
INSERT INTO maintenance_aircraft (id, version, category, aircraft_type, registration) VALUES ('ac-doc', 0, 'AIRCRAFT', 'ASK 21', 'D-DOCS');
INSERT INTO maintenance_task (id, version, aircraft_id, template_id, title, skill_level, status, created_at) VALUES
    ('task-doc', 0, 'ac-doc', 'tpl-doc', 'Rumpf reinigen', 'BEGINNER', 'OPEN', now());
INSERT INTO maintenance_template_document (template_id, position, title, url) VALUES ('tpl-doc', 0, 'Handbuch', 'https://example.com/a');
INSERT INTO maintenance_task_document (task_id, position, url) VALUES ('task-doc', 0, 'https://example.com/b');

-- V4.16: an event with the settings of the module
INSERT INTO club_event (id, version, name, starts_at, ends_at, status, quorum_type, quorum_value, last_activity_at) VALUES
    ('ev-1', 0, 'Jahreshauptversammlung', '2027-03-05 19:00:00', '2027-03-05 22:00:00', 'PLANNED', 'PERCENT', 25, now());
INSERT INTO club_event_setting (id, version, retention_days, waiting_months, youth_age) VALUES ('evs-1', 0, NULL, 6, 18);
INSERT INTO club_event_voting_status (setting_id, name) VALUES ('evs-1', 'Aktiv');

-- V4.22: an event that ended, with its votes and its minutes
INSERT INTO club_event (id, version, name, starts_at, status, started_at, ended_at, final_votes, final_quorum, protocol_saved_at, last_activity_at) VALUES
    ('ev-2', 0, 'Herbstversammlung', '2026-10-01 19:00:00', 'ENDED', now(), now(), 80, 20, now(), now());

-- V4.18: the youth is represented, one attendee joined and one was entered
UPDATE club_event SET join_code = 'ABCD2345', youth_representative_id = (SELECT min(id) FROM participant) WHERE id = 'ev-1';
INSERT INTO club_event_attendee (id, version, event_id, participant_id, name, voting_reason, joined_at, self_joined) VALUES
    ('att-1', 0, 'ev-1', (SELECT min(id) FROM participant), 'Muster, Max', 'ELIGIBLE', now(), true),
    ('att-2', 0, 'ev-1', NULL, 'Ehemalig, Eva', 'STATUS', now(), false);

-- V4.20: a public and an anonymous poll with their votes, one attendee excluded
INSERT INTO club_event_poll (id, version, event_id, position, question, type, answer_type, status, opened_at) VALUES
    ('poll-1', 0, 'ev-1', 0, 'Entlastung?', 'PUBLIC', 'YES_NO', 'OPEN', now()),
    ('poll-2', 0, 'ev-1', 1, 'Vorstand?', 'ANONYMOUS', 'CUSTOM', 'OPEN', now());
INSERT INTO club_event_poll_option (id, poll_id, position, kind, label) VALUES ('opt-1', 'poll-1', 0, 'YES', NULL), ('opt-2', 'poll-2', 0, 'CUSTOM', 'Anna');
INSERT INTO club_event_poll_exclusion (poll_id, attendee_id) VALUES ('poll-1', 'att-2');
INSERT INTO club_event_public_vote (poll_id, attendee_id, youth, option_id) VALUES ('poll-1', 'att-1', false, 'opt-1');
INSERT INTO club_event_poll_participation (poll_id, attendee_id, youth) VALUES ('poll-2', 'att-1', false);
INSERT INTO club_event_ballot (id, poll_id, option_id) VALUES ('ballot-1', 'poll-2', 'opt-2');

-- V4.23: notifications of an event and of a poll
INSERT INTO user_notification (id, version, user_id, type, event_id, poll_id, created_at, tenant_id) VALUES
    ('n-event', 0, 'u-member', 'EVENT_PUBLISHED', 'ev-1', NULL, now(), '7e0a0000-0000-4000-8000-000000000001'),
    ('n-poll', 0, 'u-member', 'EVENT_POLL_OPENED', 'ev-1', 'poll-1', now(), '7e0a0000-0000-4000-8000-000000000001');

-- V4.26: a motion of a member and the board, with its file, which a poll decides on
INSERT INTO club_event_motion (id, version, event_id, position, title, url, file_name, content_type, size_bytes, created_at) VALUES
    ('motion-1', 0, 'ev-1', 0, 'Neue Winde', 'https://example.com/antrag', 'antrag.pdf', 'application/pdf', 4, now());
INSERT INTO club_event_motion_mover (motion_id, position, participant_id, name) VALUES
    ('motion-1', 0, (SELECT min(id) FROM participant), 'Muster, Eva'), ('motion-1', 1, NULL, 'Vorstand');
INSERT INTO club_event_motion_file (id, version, motion_id, data) VALUES ('motion-file-1', 0, 'motion-1', '\x25504446');
UPDATE club_event_poll SET motion_id = 'motion-1' WHERE id = 'poll-1';

-- V4.30: a task category named by a template and a task
INSERT INTO maintenance_task_category (id, version, name, position, color) VALUES ('tcat-1', 0, 'Rumpf', 0, 'ORANGE');
UPDATE maintenance_template SET task_category_id = 'tcat-1' WHERE id = 'tpl-doc';
UPDATE maintenance_task SET task_category_id = 'tcat-1' WHERE id = 'task-doc';

-- V4.34: a photo and an uploaded manual of an aircraft, a link to the manual of another one
INSERT INTO maintenance_aircraft_file (id, version, aircraft_id, kind, file_name, content_type, size_bytes, uploaded_at) VALUES
    ('acf-photo', 0, 'ac-doc', 'PHOTO', 'ask21.jpg', 'image/jpeg', 4, now()),
    ('acf-manual', 0, 'ac-doc', 'MANUAL', 'afm.pdf', 'application/pdf', 4, now());
INSERT INTO maintenance_aircraft_file_content (id, version, file_id, data) VALUES
    ('acf-photo-c', 0, 'acf-photo', '\xffd8ffe0'), ('acf-manual-c', 0, 'acf-manual', '\x25504446');
UPDATE maintenance_aircraft SET manual_url = 'https://example.com/handbuch.pdf' WHERE id <> 'ac-doc';

-- V4.36: a photo of a defect and its entry in the activity log
INSERT INTO maintenance_defect_photo (id, version, defect_id, uploaded_by_id, uploaded_at, filename, content_type, size_bytes) VALUES
    ('dph-1', 0, 'd-1', 'u-member', now(), 'haube.jpg', 'image/jpeg', 4);
INSERT INTO maintenance_defect_photo_content (id, version, photo_id, data) VALUES ('dph-1-c', 0, 'dph-1', '\xffd8ffe0');
INSERT INTO maintenance_defect_event (id, version, defect_id, action, actor_id, content, created_at) VALUES
    ('dev-photo', 0, 'd-1', 'PHOTO_ADDED', 'u-member', 'haube.jpg', now());

-- V4.38: an inventory item with a photo and its small version
INSERT INTO maintenance_inventory_item (id, version, name, kind, counting, quantity) VALUES ('inv-photo', 0, 'Motoröl', 'CONSUMABLE', 'COUNT', 3);
INSERT INTO maintenance_inventory_photo (id, version, item_id, filename, content_type, thumbnail_content_type, size_bytes, uploaded_at) VALUES
    ('iph-1', 0, 'inv-photo', 'oel.jpg', 'image/jpeg', 'image/jpeg', 4, now());
INSERT INTO maintenance_inventory_photo_content (id, version, photo_id, data, thumbnail) VALUES ('iph-1-c', 0, 'iph-1', '\xffd8ffe0', '\xffd8ffe0');

-- V4.40: a defect with one of the classifications every club got
UPDATE maintenance_defect SET classification_id = (SELECT id FROM maintenance_defect_classification WHERE name = 'Unklar') WHERE id = 'd-1';

-- V4.50: the schema of an aircraft and a defect marked on it, with its entry in the activity log
INSERT INTO maintenance_aircraft_schema (id, version, aircraft_id, engine, tail, wing_position, wing_span, seats, landing_gear,
    winglets, flaps, airbrakes, wing_struts) VALUES ('acs-1', 0, 'a-1', 'NONE', 'T', 'MID', 'LONG', 'TANDEM', 'CENTRAL_NOSE', false, false, true, false);
UPDATE maintenance_defect SET location_view = 'BOTTOM', location_zone = 'WING_LEFT', location_u = 0.6, location_v = 0.1 WHERE id = 'd-1';
INSERT INTO maintenance_defect_event (id, version, defect_id, action, actor_id, content, created_at) VALUES
    ('dev-location', 0, 'd-1', 'LOCATION_SET', 'u-member', 'WING_LEFT/BOTTOM', now());

-- V4.42: an incident without equipment
INSERT INTO maintenance_logbook_entry (id, version, entry_date, kind, summary, created_by_id, created_at) VALUES
    ('log-incident', 0, '2026-05-01', 'INCIDENT', 'Fast-Zusammenstoß am Rollweg', 'u-member', now());

-- V4.43: the service that makes flight directors
INSERT INTO service (id, version, servicename, add_at_import) VALUES ('srv-director', 0, 'Betriebsleiter', false);
INSERT INTO operations_role_service (id, version, role, service_id) VALUES ('ors-1', 0, 'FLIGHT_DIRECTOR', 'srv-director');

-- V4.45: directions, sectors, contacts, a document and where the ropes lie
INSERT INTO operations_direction (id, version, name, position) VALUES ('dir-25', 0, '25', 0), ('dir-07', 0, '07', 1);
INSERT INTO winch_day (id, version, day_date, direction_id, direction_name, direction_set_by_id, direction_set_at) VALUES
    ('wd-direction', 0, '2026-05-02', 'dir-25', '25', 'u-admin', now());
INSERT INTO operations_sector (id, version, name, description, position) VALUES ('sec-n', 0, 'Nord', 'bis FL 75', 0);
INSERT INTO operations_contact (id, version, kind, name, phone, note, position) VALUES ('con-1', 0, 'EMERGENCY', 'Rettungsdienst', '112', NULL, 0);
INSERT INTO operations_document (id, version, title, file_name, content_type, size_bytes, position, uploaded_by_id, uploaded_at) VALUES
    ('odoc-1', 0, 'Betriebshandbuch', 'handbuch.pdf', 'application/pdf', 4, 0, 'u-admin', now());
INSERT INTO operations_document_content (id, version, document_id, data) VALUES ('odoc-1-c', 0, 'odoc-1', '\x25504446');
INSERT INTO winch_rope (id, version, name, position, active, retirement_key) VALUES ('rope-fabric', 0, 'Stoffseil', 1, true, '');
INSERT INTO winch_rope_position (id, version, name, position) VALUES ('rpos-l', 0, 'links', 0), ('rpos-r', 0, 'rechts', 1);
UPDATE winch_rope SET rope_position_id = 'rpos-l' WHERE id = 'rope-fabric';
INSERT INTO operations_direction_rope (id, version, direction_id, rope_id, rope_position_id) VALUES ('odr-1', 0, 'dir-07', 'rope-fabric', 'rpos-r');

-- V4.47: a day of the flight operations with a release, its correction and the logbook entry of the day
INSERT INTO flight_ops_day (id, version, ops_date, running) VALUES ('fod-1', 0, '2026-05-02', false);
INSERT INTO flight_ops_event (id, version, day_id, seq, type, occurred_at, recorded_at, recorded_by_id, recorded_by_name, director_id, director_name) VALUES
    ('foe-0', 0, 'fod-1', 0, 'STARTED', '2026-05-02 08:00:00+00', '2026-05-02 08:00:00+00', 'u-admin', 'Ada Admin', NULL, NULL),
    ('foe-1', 0, 'fod-1', 1, 'DIRECTOR_TAKEN_OVER', '2026-05-02 08:00:00+00', '2026-05-02 08:00:00+00', 'u-admin', 'Ada Admin', 'u-admin', 'Ada Admin');
INSERT INTO flight_ops_event (id, version, day_id, seq, type, occurred_at, recorded_at, recorded_by_id, recorded_by_name, sector_id, sector_name,
    upper_altitude, upper_unit, contact) VALUES
    ('foe-2', 0, 'fod-1', 2, 'SECTOR_GRANTED', '2026-05-02 09:00:00+00', '2026-05-02 09:01:00+00', 'u-admin', 'Ada Admin', 'sec-n', 'Nord', 75, 'FL', 'Langen');
INSERT INTO flight_ops_event (id, version, day_id, seq, type, occurred_at, recorded_at, recorded_by_id, recorded_by_name, refers_to_id, voided, comment) VALUES
    ('foe-3', 0, 'fod-1', 3, 'CORRECTED', '2026-05-02 09:00:00+00', '2026-05-02 09:05:00+00', 'u-admin', 'Ada Admin', 'foe-2', true, 'Versehentlich');
INSERT INTO flight_ops_event (id, version, day_id, seq, type, occurred_at, recorded_at) VALUES
    ('foe-4', 0, 'fod-1', 4, 'ENDED', '2026-05-02 17:00:00+00', '2026-05-02 17:00:00+00');
INSERT INTO maintenance_logbook_entry (id, version, entry_date, kind, summary, created_by_id, created_at, flight_ops_day_id) VALUES
    ('log-flight', 0, '2026-05-02', 'FLIGHT_OPS', '–', 'u-admin', now(), 'fod-1');

-- V4.60: the flight instructor of the day
INSERT INTO flight_ops_event (id, version, day_id, seq, type, occurred_at, recorded_at, recorded_by_id, recorded_by_name, instructor_id, instructor_name) VALUES
    ('foe-5', 0, 'fod-1', 5, 'INSTRUCTOR_SET', '2026-05-02 08:00:00+00', '2026-05-02 17:01:00+00', 'u-admin', 'Ada Admin', 'u-admin', 'Ada Admin');

-- V4.52: a task that waits for another one
INSERT INTO maintenance_task (id, version, aircraft_id, title, skill_level, status, created_at) VALUES
    ('task-after', 0, 'ac-doc', 'Rumpf polieren', 'BEGINNER', 'OPEN', now());
INSERT INTO maintenance_task_prerequisite (id, task_id, prerequisite_id) VALUES ('tpre-1', 'task-after', 'task-doc');

-- V4.54: a template whose tasks wait for the ones of another template
INSERT INTO maintenance_template (id, version, title, skill_level, category) VALUES ('tpl-after', 0, 'Rumpf polieren', 'BEGINNER', 'AIRCRAFT');
INSERT INTO maintenance_template_prerequisite (id, template_id, prerequisite_id) VALUES ('tplpre-1', 'tpl-after', 'tpl-doc');

-- V4.61: an activity with type, organizer and registration
INSERT INTO club_event (id, version, name, starts_at, last_activity_at, kind, type_id, self_registration, registration_until, max_participants) VALUES
    ('activity-1', 0, 'Sommerlager', '2026-07-01 10:00:00', now(), 'ACTIVITY', (SELECT min(id) FROM club_event_type), true, '2026-06-15', 40);
INSERT INTO club_event_organizer (event_id, user_id) VALUES ('activity-1', 'u-admin');
INSERT INTO club_event_registration (id, version, event_id, participant_id, status, companions, invited_at, answered_at) VALUES
    ('reg-1', 0, 'activity-1', (SELECT min(id) FROM participant), 'ACCEPTED', 2, now(), now());

-- V4.63: its board with an assignee, a template of its own and the notification
INSERT INTO maintenance_task_category (id, version, name, position, color, scope) VALUES ('tcat-event', 0, 'Verpflegung', 0, 'EMERALD', 'EVENT');
INSERT INTO maintenance_template (id, version, title, scope, category, task_category_id) VALUES ('tpl-event', 0, 'Zelt aufbauen', 'EVENT', NULL, 'tcat-event');
INSERT INTO maintenance_template_event_type (template_id, type_id) VALUES ('tpl-event', (SELECT min(id) FROM club_event_type));
INSERT INTO maintenance_task (id, version, event_id, template_id, title, status, created_at) VALUES ('task-event', 0, 'activity-1', 'tpl-event', 'Zelt aufbauen', 'OPEN', now());
INSERT INTO maintenance_task_assignee (task_id, user_id) VALUES ('task-event', 'u-admin');
INSERT INTO user_notification (id, version, tenant_id, user_id, type, event_id, task_id, created_at) VALUES
    ('note-task', 0, current_setting('app.tenant_id'), 'u-admin', 'EVENT_TASK_ASSIGNED', 'activity-1', 'task-event', now());

-- V4.65: the interfaces and aviation data of the flight preparation
INSERT INTO flight_prep_interface (id, version, kind, address, enabled, last_error, last_error_at, data_loaded_at) VALUES
    ('fpi-1', 0, 'OPENAIP', NULL, true, 'UNREACHABLE', now(), now());
INSERT INTO flight_prep_airspace (id, name, country, airspace_type, airspace_class, airspace_group, lower_value, lower_unit, lower_datum, upper_value, upper_unit, upper_datum,
    lower_metres, on_demand, on_request, by_notam, min_lon, min_lat, max_lon, max_lat, geometry) VALUES
    ('fpa-1', 'Musterstadt', 'DE', 'CTR', 'D', 'CONTROLLED', 0, 'FT', 'GND', 2500, 'FT', 'MSL', 0, false, false, false, 9, 50, 9.1, 50.1,
     '{"type":"Polygon","coordinates":[[[9,50],[9.1,50],[9.1,50.1],[9,50]]]}');
INSERT INTO flight_prep_airfield (id, name, country, airfield_type, lon, lat, runways, ppr, winch_only) VALUES
    ('fpf-1', 'Musterstadt', 'DE', 'GLIDER_SITE', 9, 50, '[]', false, false);
INSERT INTO flight_prep_reporting_point (id, name, country, lon, lat, compulsory) VALUES ('fpp-1', 'WHISKEY', 'DE', 9.05, 50.05, true);

-- V4.67: an aircraft and a route of the flight preparation
INSERT INTO flight_prep_aircraft (id, version, aircraft_type, registration, glide_ratio, deviations) VALUES ('fpac-1', 0, 'ASK 21', 'D-0021', 34.0, '[{"heading":0,"deviation":-2}]');
INSERT INTO flight_prep_aircraft (id, version, aircraft_id, glide_ratio, deviations, ballast) VALUES ('fpac-2', 0, 'ac-doc', 34.0, '[]', '{"litres":100,"cruiseSpeed":120}');
INSERT INTO flight_prep_route (id, version, user_id, name, updated_at, content) VALUES
    ('fpr-1', 0, 'u-admin', 'Dreieck', now(), '{"points":[{"name":"A"},{"name":"B"}],"legs":[{}],"aircraft":{"deviations":[]}}');
