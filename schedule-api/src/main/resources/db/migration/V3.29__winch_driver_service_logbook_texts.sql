-- Settings of the winch book: the service of the winch drivers (needed by winch instructors) and the texts the winch
-- book writes into the logbook of the winch, both chosen by winch book administrators instead of fixed in the code.

-- the service a winch instructor must have; null until chosen (nobody is an effective instructor until then)
ALTER TABLE winch_book_setting ADD COLUMN winch_driver_service_id character varying(36);
ALTER TABLE winch_book_setting ADD CONSTRAINT fk_winch_book_setting_driver_service
    FOREIGN KEY (winch_driver_service_id) REFERENCES service (id) ON DELETE SET NULL;

-- One template per line of the logbook entry of a winch book day. Placeholders {name}, plural forms
-- {name|one|many}, optional parts in [ ] (dropped when a placeholder in them is empty or 0). The application only
-- reads and replaces these rows, so every key always has its row.
CREATE TABLE winch_logbook_text (
    text_key character varying(40) NOT NULL,
    template character varying(300) NOT NULL,
    CONSTRAINT winch_logbook_text_pkey PRIMARY KEY (text_key),
    CONSTRAINT winch_logbook_text_key_check CHECK (text_key IN ('SUMMARY', 'SUMMARY_LAUNCHES', 'SUMMARY_INCIDENTS', 'DAY_REMARK', 'ROPE',
        'INCIDENT', 'ANSWER', 'ANSWER_YES', 'ANSWER_NO', 'INCIDENT_MATERIAL', 'ROPE_REMARK', 'PHOTOS', 'TRAINING_HEADER', 'TRAINING'))
);

-- the texts written so far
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
    ('ROPE_REMARK', '• Bemerkung: {remark}'),
    ('PHOTOS', '• {photos} {photos|Foto|Fotos} im Windenbuch'),
    ('TRAINING_HEADER', 'Ausbildung'),
    ('TRAINING', '• {student} – {launches} {launches|Schlepp|Schlepps}[ (Ausbilder: {instructor})]');
