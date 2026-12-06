-- 1. The days of the winch book appear in the logbook of the winch (the equipment the winch book is linked to). The
--    entry of a day is written by the winch book and follows every change of the day; it is removed with the day.
ALTER TABLE maintenance_logbook_entry ADD COLUMN winch_day_id character varying(36);
ALTER TABLE maintenance_logbook_entry ADD CONSTRAINT maintenance_logbook_entry_winch_day_unique UNIQUE (winch_day_id);
ALTER TABLE maintenance_logbook_entry ADD CONSTRAINT fk_maintenance_logbook_entry_winch_day
    FOREIGN KEY (winch_day_id) REFERENCES winch_day (id) ON DELETE CASCADE;

ALTER TABLE maintenance_logbook_entry DROP CONSTRAINT maintenance_logbook_entry_kind;
ALTER TABLE maintenance_logbook_entry ADD CONSTRAINT maintenance_logbook_entry_kind CHECK (kind IN ('REPAIR', 'MAINTENANCE', 'WINCH_BOOK'));

-- 2. Questions the winch driver answers when recording an incident of a type (e.g. "Was the rope break fixed?").
--    options: the choices of CHOICE questions, one per line.
CREATE TABLE winch_incident_question (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    type_id character varying(36) NOT NULL,
    position int4 NOT NULL,
    question character varying(300) NOT NULL,
    answer_type character varying(20) NOT NULL,
    options character varying(2000),
    required boolean DEFAULT true NOT NULL,
    CONSTRAINT winch_incident_question_pkey PRIMARY KEY (id),
    CONSTRAINT winch_incident_question_answer_type CHECK (answer_type IN ('TEXT', 'YES_NO', 'NUMBER', 'CHOICE')),
    CONSTRAINT fk_winch_incident_question_type FOREIGN KEY (type_id) REFERENCES winch_incident_type (id) ON DELETE CASCADE
);

CREATE INDEX idx_winch_incident_question_type ON winch_incident_question (type_id);

-- The answers of an incident; question text and answer type are kept, so the answer still reads when the question is
-- changed or removed.
CREATE TABLE winch_incident_answer (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    incident_id character varying(36) NOT NULL,
    question_id character varying(36),
    position int4 NOT NULL,
    question character varying(300) NOT NULL,
    answer_type character varying(20) NOT NULL,
    answer character varying(1000) NOT NULL,
    CONSTRAINT winch_incident_answer_pkey PRIMARY KEY (id),
    CONSTRAINT winch_incident_answer_answer_type CHECK (answer_type IN ('TEXT', 'YES_NO', 'NUMBER', 'CHOICE')),
    CONSTRAINT fk_winch_incident_answer_incident FOREIGN KEY (incident_id) REFERENCES winch_incident (id) ON DELETE CASCADE,
    CONSTRAINT fk_winch_incident_answer_question FOREIGN KEY (question_id) REFERENCES winch_incident_question (id) ON DELETE SET NULL
);

CREATE INDEX idx_winch_incident_answer_incident ON winch_incident_answer (incident_id);
CREATE INDEX idx_winch_incident_answer_question ON winch_incident_answer (question_id);

-- The example of the club: a rope break asks whether it was fixed.
INSERT INTO winch_incident_question (id, version, type_id, position, question, answer_type, options, required)
SELECT '8d2f0b3a-1c5e-4f3b-9d74-000000000001', 0, id, 0, 'Wurde der Seilriss behoben?', 'YES_NO', NULL, true
FROM winch_incident_type WHERE id = '7c1e9a2f-0b4d-4e2a-8c63-000000000001';

-- 3. Material of the inventory used for an incident (e.g. a new weak link). Name and unit are kept, so the line still
--    reads after the item was deleted; quantity is set for items counted as COUNT (booked out of the stock).
CREATE TABLE winch_incident_material (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    incident_id character varying(36) NOT NULL,
    item_id character varying(36),
    item_name character varying(255) NOT NULL,
    unit character varying(30),
    quantity int4,
    position int4 NOT NULL,
    CONSTRAINT winch_incident_material_pkey PRIMARY KEY (id),
    CONSTRAINT winch_incident_material_quantity CHECK (quantity IS NULL OR quantity > 0),
    CONSTRAINT fk_winch_incident_material_incident FOREIGN KEY (incident_id) REFERENCES winch_incident (id) ON DELETE CASCADE,
    CONSTRAINT fk_winch_incident_material_item FOREIGN KEY (item_id) REFERENCES maintenance_inventory_item (id) ON DELETE SET NULL
);

CREATE INDEX idx_winch_incident_material_incident ON winch_incident_material (incident_id);
CREATE INDEX idx_winch_incident_material_item ON winch_incident_material (item_id);

-- 4. The history of an inventory item records the change of the stock (e.g. -3 taken out), not only the stock after
--    the action. Earlier entries get the difference to the entry before them.
ALTER TABLE maintenance_inventory_history ADD COLUMN quantity_change int4;

UPDATE maintenance_inventory_history h SET quantity_change = h.quantity - (
    SELECT p.quantity FROM maintenance_inventory_history p
    WHERE p.item_id = h.item_id AND (p.created_at < h.created_at OR (p.created_at = h.created_at AND p.id < h.id))
    ORDER BY p.created_at DESC, p.id DESC
    LIMIT 1)
WHERE h.action <> 'CREATED' AND h.quantity IS NOT NULL;

-- Material booked by incidents of the winch book, and the stocktaking of maintenance administrators.
ALTER TABLE maintenance_inventory_history DROP CONSTRAINT maintenance_inventory_history_action;
ALTER TABLE maintenance_inventory_history ADD CONSTRAINT maintenance_inventory_history_action
    CHECK (action IN ('CREATED', 'UPDATED', 'COUNTED', 'LOGBOOK_CONSUMED', 'LOGBOOK_RETURNED',
        'TASK_CONSUMED', 'TASK_RETURNED', 'DEFECT_CONSUMED', 'DEFECT_RETURNED', 'WINCH_CONSUMED', 'WINCH_RETURNED', 'STOCKTAKEN'));
