-- What a new club starts with: the same defaults the migrations once gave the first one. Run by ClubTemplate when a club
-- is created, with the club set, so the column default fills tenant_id. ${uuid} is a new id each time. Afterwards these
-- rows are settings of the club; changes here only apply to clubs created later.
-- Left out on purpose: the security question of the Vereinsflieger sign in, every club sets its own with its key.
-- A key or setting that every club needs belongs here and in a migration for the existing clubs.

INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES
    ('${uuid}', 0, 'min_participation_count', '4'),
    ('${uuid}', 0, 'default_min_assignments', '2'),
    ('${uuid}', 0, 'default_max_assignments', '5'),
    -- nobody knows it until the club sets its own
    ('${uuid}', 0, 'alarm_password', '${uuid}');

INSERT INTO member_status (id, version, name, add_to_schedule, default_available, position) VALUES
    ('${uuid}', 0, 'Aktiv', true, true, 0),
    ('${uuid}', 0, 'Aktiv auf Probe', true, true, 1),
    ('${uuid}', 0, 'Kombimitglied', true, true, 2),
    ('${uuid}', 0, 'Passiv', true, false, 3),
    ('${uuid}', 0, 'Passiv (fliegend)', true, false, 4),
    ('${uuid}', 0, 'Fördernd', false, false, 5);

INSERT INTO maintenance_defect_classification (id, version, name, priority, position) VALUES
    ('${uuid}', 0, 'Lackschäden', 'LOW', 0),
    ('${uuid}', 0, 'Unklar', 'HIGH', 1),
    ('${uuid}', 0, 'Piloteninfos', 'NORMAL', 2);

INSERT INTO club_event_type (id, version, name, position) VALUES
    ('${uuid}', 0, 'Fliegerlager', 0),
    ('${uuid}', 0, 'Fly-In', 1),
    ('${uuid}', 0, 'Fest', 2);

INSERT INTO winch_book_setting (id, version) VALUES ('${uuid}', 0);

INSERT INTO operations_setting (id, version) VALUES ('${uuid}', 0);

INSERT INTO winch_rope (id, version, name, position, active, retirement_key, launch_offset) VALUES
    ('${uuid}', 0, 'Seil 1', 0, true, '', 0),
    ('${uuid}', 0, 'Seil 2', 1, true, '', 0);

INSERT INTO winch_incident_type (id, version, name, position, active) VALUES
    ('${uuid}', 0, 'Seilriss', 0, true),
    ('${uuid}', 0, 'Sollbruchstellenriss', 1, true),
    ('${uuid}', 0, 'Vorseilriss', 2, true),
    ('${uuid}', 0, 'Schlaufe', 3, true),
    ('${uuid}', 0, 'Sonstiges', 4, true);

INSERT INTO winch_incident_question (id, version, type_id, position, question, answer_type, options, required)
SELECT '${uuid}', 0, id, 0, 'Wurde der Seilriss behoben?', 'YES_NO', NULL, true
FROM winch_incident_type WHERE name = 'Seilriss' AND tenant_id = current_setting('app.tenant_id');

INSERT INTO winch_logbook_text (text_key, template) VALUES
    ('SUMMARY', 'Windenbetrieb[: {parts}]'),
    ('SUMMARY_LAUNCHES', '{launches} {launches|Start|Starts}'),
    ('SUMMARY_INCIDENTS', '{incidents} {incidents|Vorfall|Vorfälle}[ ({types})]'),
    ('DAY_REMARK', 'Bemerkung des Tages: {remark}'),
    ('ROPE', '{rope}[ – {launches} {launches|Start|Starts}]'),
    ('INCIDENT', '• {time} {type}[ ({driver})][: {comment}]'),
    ('ANSWER', '  {question} {answer}'),
    ('ANSWER_YES', 'Ja'),
    ('ANSWER_NO', 'Nein'),
    ('INCIDENT_MATERIAL', '  Material: {material}'),
    ('INCOMPATIBLE_MATERIAL', '  ⚠ ACHTUNG – nicht zueinander passendes Material verwendet: {material}'),
    ('ROPE_REMARK', '• Bemerkung: {remark}'),
    ('PHOTOS', '• {photos} {photos|Foto|Fotos} im Windenbuch'),
    ('TRAINING_HEADER', 'Ausbildung'),
    ('TRAINING', '• {student} – {launches} {launches|Schlepp|Schlepps}[ (Ausbilder: {instructor})]'),
    ('ROPE_RETIRED', '{rope} ausgebucht[ nach {launches} {launches|Start|Starts}]'),
    ('ROPE_RETIRED_USE', 'Im Einsatz[ vom {from}] bis {to}[, an {days} {days|Tag|Tagen}][, {launches} {launches|Start|Starts}]'),
    ('ROPE_RETIRED_INCIDENTS', '{incidents} {incidents|Vorfall|Vorfälle}[: {types}]'),
    ('ROPE_RETIRED_COMMENT', 'Grund: {comment}');
