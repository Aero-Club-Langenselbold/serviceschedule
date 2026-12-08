-- 1. Compound material of the inventory: two items that work together (nut A only with bolt B). The link is symmetric
--    and stored once, the smaller id first; it is not transitive (A–B and B–C says nothing about A–C).
CREATE TABLE maintenance_inventory_compatibility (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    item_id character varying(36) NOT NULL,
    other_item_id character varying(36) NOT NULL,
    CONSTRAINT maintenance_inventory_compatibility_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_inventory_compatibility_order CHECK (item_id < other_item_id),
    CONSTRAINT uk_maintenance_inventory_compatibility UNIQUE (item_id, other_item_id),
    CONSTRAINT fk_maintenance_inventory_compatibility_item FOREIGN KEY (item_id) REFERENCES maintenance_inventory_item (id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_inventory_compatibility_other FOREIGN KEY (other_item_id) REFERENCES maintenance_inventory_item (id) ON DELETE CASCADE
);

CREATE INDEX idx_maintenance_inventory_compatibility_other ON maintenance_inventory_compatibility (other_item_id);

-- 2. The material that may be used to fix an incident of a type; none = every item of the inventory.
CREATE TABLE winch_incident_type_material (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    type_id character varying(36) NOT NULL,
    item_id character varying(36) NOT NULL,
    CONSTRAINT winch_incident_type_material_pkey PRIMARY KEY (id),
    CONSTRAINT uk_winch_incident_type_material UNIQUE (type_id, item_id),
    CONSTRAINT fk_winch_incident_type_material_type FOREIGN KEY (type_id) REFERENCES winch_incident_type (id) ON DELETE CASCADE,
    CONSTRAINT fk_winch_incident_type_material_item FOREIGN KEY (item_id) REFERENCES maintenance_inventory_item (id) ON DELETE CASCADE
);

CREATE INDEX idx_winch_incident_type_material_item ON winch_incident_type_material (item_id);

-- 3. Material lines of an incident that do not fit another line of it (compound material of different compounds),
--    as found when the incident was recorded; the logbook entry of the day is marked while it holds such lines.
ALTER TABLE winch_incident_material ADD COLUMN incompatible boolean DEFAULT false NOT NULL;
ALTER TABLE maintenance_logbook_entry ADD COLUMN incompatible_material boolean DEFAULT false NOT NULL;

-- 4. The line of the logbook naming them.
ALTER TABLE winch_logbook_text DROP CONSTRAINT winch_logbook_text_key_check;
ALTER TABLE winch_logbook_text ADD CONSTRAINT winch_logbook_text_key_check CHECK (text_key IN ('SUMMARY', 'SUMMARY_LAUNCHES', 'SUMMARY_INCIDENTS',
    'DAY_REMARK', 'ROPE', 'INCIDENT', 'ANSWER', 'ANSWER_YES', 'ANSWER_NO', 'INCIDENT_MATERIAL', 'INCOMPATIBLE_MATERIAL', 'ROPE_REMARK', 'PHOTOS',
    'TRAINING_HEADER', 'TRAINING'));
INSERT INTO winch_logbook_text (text_key, template) VALUES
    ('INCOMPATIBLE_MATERIAL', '  ⚠ ACHTUNG – nicht zueinander passendes Material verwendet: {material}');
