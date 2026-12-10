-- Retiring a rope writes an entry into the logbook of the winch (a maintenance entry of its own, editable like any
-- other). Its lines are templates like the other texts of the winch book.
ALTER TABLE winch_logbook_text DROP CONSTRAINT winch_logbook_text_key_check;
ALTER TABLE winch_logbook_text ADD CONSTRAINT winch_logbook_text_key_check CHECK (text_key IN ('SUMMARY', 'SUMMARY_LAUNCHES', 'SUMMARY_INCIDENTS',
    'DAY_REMARK', 'ROPE', 'INCIDENT', 'ANSWER', 'ANSWER_YES', 'ANSWER_NO', 'INCIDENT_MATERIAL', 'INCOMPATIBLE_MATERIAL', 'ROPE_REMARK', 'PHOTOS',
    'TRAINING_HEADER', 'TRAINING', 'ROPE_RETIRED', 'ROPE_RETIRED_USE', 'ROPE_RETIRED_INCIDENTS', 'ROPE_RETIRED_COMMENT'));
INSERT INTO winch_logbook_text (text_key, template) VALUES
    ('ROPE_RETIRED', '{rope} ausgebucht[ nach {launches} {launches|Start|Starts}]'),
    ('ROPE_RETIRED_USE', 'Im Einsatz[ vom {from}] bis {to}[, an {days} {days|Tag|Tagen}][, {launches} {launches|Start|Starts}]'),
    ('ROPE_RETIRED_INCIDENTS', '{incidents} {incidents|Vorfall|Vorfälle}[: {types}]'),
    ('ROPE_RETIRED_COMMENT', 'Grund: {comment}');
