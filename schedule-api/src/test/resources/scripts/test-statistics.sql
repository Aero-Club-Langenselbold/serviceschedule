-- Data of the statistics tests, evaluated for 2025 (Europe/Berlin). Rows marked "outside" lie before 2025 and must not count.
-- Users: 1234 = test@test.com (participant "Test, Tina"), 5678 = admin@test.de (no participant, named by username).

-- winch book
INSERT INTO winch_rope (id, version, name, position, active, launch_offset) VALUES
    ('st-r1', 0, 'Seil 1', 0, true, 0),
    ('st-r2', 0, 'Seil 2', 1, true, 0),
    ('st-r3', 0, 'Altes Seil', 2, false, 0);
INSERT INTO winch_incident_type (id, version, name, position, active) VALUES
    ('st-t1', 0, 'Seilriss', 0, true),
    ('st-t2', 0, 'Schlaufe', 1, true);
INSERT INTO winch_day (id, version, day_date) VALUES
    ('st-d1', 0, '2025-05-03'),
    ('st-d2', 0, '2025-06-10'),
    ('st-d3', 0, '2024-12-31'); -- outside
INSERT INTO winch_day_driver (day_id, user_id) VALUES
    ('st-d1', '1234'), ('st-d1', '5678'), ('st-d2', '1234'), ('st-d3', '5678');
INSERT INTO winch_launch_count (id, version, day_id, rope_id, launches) VALUES
    ('st-l1', 0, 'st-d1', 'st-r1', 10),
    ('st-l2', 0, 'st-d1', 'st-r2', 5),
    ('st-l3', 0, 'st-d2', 'st-r1', 7),
    ('st-l4', 0, 'st-d3', 'st-r1', 100);
INSERT INTO winch_incident (id, version, day_id, rope_id, type_id, driver_id, created_at) VALUES
    ('st-i1', 0, 'st-d1', 'st-r1', 'st-t1', '1234', '2025-05-03 10:00:00+00'),
    ('st-i2', 0, 'st-d1', 'st-r2', 'st-t2', '5678', '2025-05-03 11:00:00+00'),
    ('st-i3', 0, 'st-d2', 'st-r1', 'st-t1', '1234', '2025-06-10 11:00:00+00'),
    ('st-i4', 0, 'st-d3', 'st-r1', 'st-t1', '5678', '2024-12-31 11:00:00+00');

-- aircraft
INSERT INTO maintenance_aircraft (id, version, aircraft_type, registration, created_at) VALUES
    ('st-a1', 0, 'ASK 21', 'D-1234', '2024-01-01 00:00:00+00'),
    ('st-a2', 0, 'LS 8', 'D-5678', '2024-01-01 00:00:00+00');

-- operations checklists
INSERT INTO operations_checklist (id, version, aircraft_id, kind, checklist_date, status, created_by_id, created_at, submitted_by_id, submitted_at, approved_by_id, approved_at) VALUES
    ('st-c1', 0, 'st-a1', 'START', '2025-05-03', 'APPROVED', '1234', '2025-05-03 08:00:00+00', '1234', '2025-05-03 10:00:00+00', '5678', '2025-05-03 12:00:00+00'),
    ('st-c2', 0, 'st-a1', 'END', '2025-05-03', 'SUBMITTED', '1234', '2025-05-03 16:00:00+00', '5678', '2025-05-03 17:00:00+00', NULL, NULL),
    ('st-c3', 0, 'st-a2', 'START', '2025-05-04', 'IN_PROGRESS', '5678', '2025-05-04 08:00:00+00', NULL, NULL, NULL, NULL),
    ('st-c4', 0, 'st-a1', 'START', '2024-05-01', 'APPROVED', '1234', '2024-05-01 08:00:00+00', '1234', '2024-05-01 09:00:00+00', '5678', '2024-05-01 10:00:00+00'); -- outside
INSERT INTO operations_checklist_item (id, version, checklist_id, position, text, result, checked_by_id, checked_at) VALUES
    ('st-ci1', 0, 'st-c1', 0, 'Haube reinigen', 'OK', '1234', '2025-05-03 09:00:00+00'),
    ('st-ci2', 0, 'st-c1', 1, 'Reifendruck', 'NOT_OK', '1234', '2025-05-03 09:10:00+00'),
    ('st-ci3', 0, 'st-c2', 0, 'Abdeckung', 'OK', '5678', '2025-05-03 16:30:00+00'),
    ('st-ci4', 0, 'st-c3', 0, 'Reifendruck', 'NOT_OK', '5678', '2025-05-04 08:10:00+00'),
    ('st-ci5', 0, 'st-c3', 1, 'Haube reinigen', NULL, NULL, NULL),
    ('st-ci6', 0, 'st-c4', 0, 'Reifendruck', 'NOT_OK', '1234', '2024-05-01 08:30:00+00'); -- outside

-- workshop visits and tasks
INSERT INTO maintenance_workshop_slot (id, version, aircraft_id, start_date, end_date) VALUES
    ('st-s1', 0, 'st-a1', '2025-03-01', '2025-03-10'),
    ('st-s2', 0, 'st-a2', '2025-12-20', '2026-01-05'),
    ('st-s3', 0, 'st-a1', '2024-01-01', '2024-01-05'); -- outside
INSERT INTO maintenance_task (id, version, aircraft_id, workshop_slot_id, title, skill_level, status, created_at, done_by_id, done_at) VALUES
    ('st-k1', 0, 'st-a1', 'st-s1', 'Jahresnachprüfung', 'BEGINNER', 'DONE', '2025-02-20 10:00:00+00', '1234', '2025-03-05 12:00:00+00'),
    ('st-k2', 0, 'st-a1', 'st-s1', 'Haube polieren', 'BEGINNER', 'DONE', '2025-02-20 10:00:00+00', '5678', '2025-03-08 12:00:00+00'),
    ('st-k3', 0, 'st-a2', 'st-s2', 'Lackierung', 'BEGINNER', 'OPEN', '2025-12-01 10:00:00+00', NULL, NULL),
    ('st-k4', 0, 'st-a2', NULL, 'Reifen wechseln', 'BEGINNER', 'DONE', '2025-07-01 08:00:00+00', '1234', '2025-07-01 10:00:00+00'),
    ('st-k5', 0, 'st-a1', 'st-s3', 'Altes', 'BEGINNER', 'DONE', '2023-12-01 08:00:00+00', '1234', '2024-01-02 10:00:00+00'); -- outside
INSERT INTO maintenance_task_history (id, version, task_id, actor_id, action, created_at) VALUES
    ('st-h1', 0, 'st-k1', '1234', 'STARTED', '2025-03-02 10:00:00+00'),
    ('st-h2', 0, 'st-k1', '1234', 'STARTED', '2025-03-04 10:00:00+00'),
    ('st-h3', 0, 'st-k2', '5678', 'STARTED', '2025-03-07 12:00:00+00'),
    ('st-h4', 0, 'st-k3', '5678', 'STARTED', '2025-12-21 09:00:00+00');

-- logbook
INSERT INTO maintenance_logbook_entry (id, version, aircraft_id, entry_date, kind, summary, created_by_id, created_at) VALUES
    ('st-lb1', 0, 'st-a1', '2025-03-05', 'MAINTENANCE', 'Jahresnachprüfung', '1234', '2025-03-05 12:00:00+00'),
    ('st-lb2', 0, 'st-a2', '2025-07-01', 'REPAIR', 'Reifen', '1234', '2025-07-01 12:00:00+00'),
    ('st-lb3', 0, 'st-a1', '2024-01-01', 'REPAIR', 'Alt', '1234', '2024-01-01 12:00:00+00'); -- outside
INSERT INTO maintenance_logbook_performer (entry_id, user_id) VALUES
    ('st-lb1', '1234'), ('st-lb1', '5678'), ('st-lb2', '1234'), ('st-lb3', '5678');

-- defects (st-f5 is open now and was reported three days ago)
INSERT INTO maintenance_defect (id, version, aircraft_id, title, priority, status, reported_by_id, reported_at, done_by_id, done_at, signed_by_id, signed_at) VALUES
    ('st-f1', 0, 'st-a1', 'Riss in der Haube', 'HIGH', 'DONE', '1234', '2025-04-01 10:00:00+00', '5678', '2025-04-03 10:00:00+00', '5678', '2025-04-04 10:00:00+00'),
    ('st-f2', 0, 'st-a1', 'Kratzer', 'NORMAL', 'OPEN', '1234', '2025-06-01 10:00:00+00', NULL, NULL, NULL, NULL),
    ('st-f3', 0, 'st-a2', 'Kein Mangel', 'LOW', 'REJECTED', '5678', '2025-05-01 10:00:00+00', '5678', '2025-05-02 10:00:00+00', NULL, NULL),
    ('st-f4', 0, 'st-a2', 'Reifen platt', 'NORMAL', 'DONE', '5678', '2024-12-30 10:00:00+00', '1234', '2025-01-02 10:00:00+00', NULL, NULL),
    ('st-f5', 0, 'st-a2', 'Bremse', 'HIGH', 'IN_PROGRESS', '1234', DATEADD('DAY', -3, CURRENT_TIMESTAMP), NULL, NULL, NULL, NULL);

-- inventory: Öl is low, Schrauben empty, Fett (level) fine
INSERT INTO maintenance_inventory_item (id, version, name, kind, counting, quantity, min_quantity, unit, created_at) VALUES
    ('st-v1', 0, 'Öl', 'CONSUMABLE', 'COUNT', 3, 5, 'l', '2024-12-01 10:00:00+00'),
    ('st-v2', 0, 'Schrauben', 'SPARE_PART', 'COUNT', 0, NULL, NULL, '2025-01-10 10:00:00+00'),
    ('st-v3', 0, 'Fett', 'CONSUMABLE', 'LEVEL', 2, NULL, NULL, '2024-12-01 10:00:00+00');
INSERT INTO maintenance_inventory_history (id, version, item_id, actor_id, action, quantity, created_at) VALUES
    ('st-vh1', 0, 'st-v1', '5678', 'CREATED', 10, '2024-12-01 10:00:00+00'),
    ('st-vh2', 0, 'st-v1', '1234', 'COUNTED', 8, '2025-02-01 10:00:00+00'),
    ('st-vh3', 0, 'st-v1', '1234', 'LOGBOOK_CONSUMED', 6, '2025-03-05 10:00:00+00'),
    ('st-vh4', 0, 'st-v1', '1234', 'LOGBOOK_RETURNED', 7, '2025-03-06 10:00:00+00'),
    ('st-vh5', 0, 'st-v1', '5678', 'COUNTED', 12, '2025-04-01 10:00:00+00'),
    ('st-vh6', 0, 'st-v1', '1234', 'COUNTED', 3, '2025-08-01 10:00:00+00'),
    ('st-vh7', 0, 'st-v2', '5678', 'CREATED', 4, '2025-01-10 10:00:00+00'),
    ('st-vh8', 0, 'st-v2', '1234', 'COUNTED', 0, '2025-09-01 10:00:00+00'),
    ('st-vh9', 0, 'st-v3', '5678', 'COUNTED', 1, '2025-10-01 10:00:00+00');

-- alarm system (UTC; January is UTC+1 in Berlin). Armed since before the period.
INSERT INTO alarm (id, version, alarm_timestamp, system_timestamp, rfid_id, internal_time, raw_data, status, armed, disarmed, sabotage, fault, alarm, zone1, zone2, zone3, zone4, zone5, zone6, zone7, zone8) VALUES
    ('st-al0', 0, '2024-12-31 20:00:00', NULL, NULL, NULL, NULL, 1, true, false, false, false, false, false, false, false, false, false, false, false, false),
    ('st-al1', 0, '2025-01-02 07:00:00', NULL, NULL, NULL, NULL, 1, false, true, false, false, false, false, false, false, false, false, false, false, false),
    ('st-al2', 0, '2025-01-02 07:01:00', NULL, 'ABCDEF1234', '08:01', 'raw', 1, false, false, false, false, false, false, false, false, false, false, false, false, false),
    ('st-al3', 0, '2025-01-02 07:02:00', NULL, 'ZZZZZ99999', '08:02', 'raw', 0, false, false, false, false, false, false, false, false, false, false, false, false, false),
    ('st-al4', 0, '2025-01-02 17:00:00', NULL, NULL, NULL, NULL, 1, true, false, false, false, false, false, false, false, false, false, false, false, false),
    ('st-al5', 0, '2025-01-02 17:30:00', NULL, NULL, NULL, NULL, 1, true, false, false, false, false, false, false, false, false, false, false, false, false),
    ('st-al6', 0, '2025-01-03 03:00:00', NULL, NULL, NULL, NULL, 1, true, false, false, false, true, false, false, true, false, false, false, false, false),
    ('st-al7', 0, '2025-01-03 03:10:00', NULL, NULL, NULL, NULL, 1, true, false, false, false, false, false, false, false, false, false, false, false, false),
    ('st-al8', 0, '2025-01-03 07:00:00', NULL, NULL, NULL, NULL, 1, false, true, false, false, false, false, false, false, false, false, false, false, false),
    ('st-al9', 0, '2025-01-03 07:01:00', NULL, 'ABCDEF1234', '08:01', 'raw', 1, false, false, false, false, false, false, false, false, false, false, false, false, false);

-- service schedules: a published season and a draft
INSERT INTO service (id, version, servicename, add_at_import) VALUES
    ('st-sv1', 0, 'Flugleiter', false),
    ('st-sv2', 0, 'Windenfahrer', false);
INSERT INTO participant (id, version, firstname, lastname, email, availability_override, date_of_birth, max_assignments, min_assignments) VALUES
    ('st-p1', 0, 'Tina', 'Test', 'test@test.com', 'AVAILABLE', '1990-01-01', 0, 0),
    ('st-p2', 0, 'Kurt', 'Kollege', 'kurt@example.org', 'AVAILABLE', '1980-01-01', 0, 0),
    ('st-p3', 0, 'Ina', 'Inaktiv', 'ina@example.org', NULL, '1980-01-01', 0, 0),
    ('st-p4', 0, 'Nina', 'Null', 'nina@example.org', 'AVAILABLE', '1980-01-01', 0, 0);
-- on the plans = at least one service; Ina has none (no longer on the plans)
INSERT INTO participant_service (participant_id, service_id, auto_assign) VALUES
    ('st-p1', 'st-sv1', true),
    ('st-p2', 'st-sv2', true),
    ('st-p4', 'st-sv1', true);
INSERT INTO plan (id, version, name, description, date_from, date_until, published) VALUES
    ('st-pl1', 0, 'Saison 2025', NULL, '2025-03-01 00:00:00', '2025-10-31 00:00:00', true),
    ('st-pl2', 0, 'Entwurf 2025', NULL, '2025-07-01 00:00:00', '2025-07-31 00:00:00', false);
INSERT INTO plan_entry (id, version, start_time, end_time, service_id, participant_id, participant_name, plan_id) VALUES
    ('st-e1', 0, '2025-05-03 09:00:00', '2025-05-03 18:00:00', 'st-sv1', 'st-p1', NULL, 'st-pl1'),
    ('st-e2', 0, '2025-05-03 09:00:00', '2025-05-03 18:00:00', 'st-sv2', 'st-p2', NULL, 'st-pl1'),
    ('st-e3', 0, '2025-05-04 09:00:00', '2025-05-04 18:00:00', 'st-sv1', 'st-p1', NULL, 'st-pl1'),
    ('st-e4', 0, '2025-06-07 09:00:00', '2025-06-07 18:00:00', 'st-sv1', 'st-p3', NULL, 'st-pl1'),
    ('st-e5', 0, '2025-06-07 09:00:00', '2025-06-07 18:00:00', 'st-sv2', NULL, 'Muster, Max', 'st-pl1'),
    ('st-e6', 0, '2024-05-01 09:00:00', '2024-05-01 18:00:00', 'st-sv1', 'st-p1', NULL, 'st-pl1'), -- outside
    ('st-e7', 0, '2025-07-05 09:00:00', '2025-07-05 18:00:00', 'st-sv1', 'st-p2', NULL, 'st-pl2');
INSERT INTO service_date (id, version, date, service_id, plan_id, mandatory_assignees, start_time, end_time) VALUES
    ('st-sd1', 0, '2025-05-03', 'st-sv1', 'st-pl1', 1, '09:00:00', '18:00:00'),
    ('st-sd2', 0, '2025-05-03', 'st-sv2', 'st-pl1', 2, '09:00:00', '18:00:00'),
    ('st-sd3', 0, '2025-05-04', 'st-sv1', 'st-pl1', 1, '09:00:00', '18:00:00'),
    ('st-sd4', 0, '2025-06-07', 'st-sv1', 'st-pl1', 1, '09:00:00', '18:00:00'),
    ('st-sd5', 0, '2025-06-07', 'st-sv2', 'st-pl1', 1, '09:00:00', '18:00:00'),
    ('st-sd6', 0, '2025-07-05', 'st-sv1', 'st-pl2', 1, '09:00:00', '18:00:00');
INSERT INTO date_participant_availability (id, version, date, requested_service_id, participant_id, plan_id) VALUES
    ('st-av1', 0, '2025-05-03', 'st-sv1', 'st-p1', 'st-pl1'),
    ('st-av2', 0, '2025-05-04', 'st-sv1', 'st-p1', 'st-pl1'),
    ('st-av3', 0, '2024-05-01', 'st-sv1', 'st-p2', 'st-pl1'); -- outside
