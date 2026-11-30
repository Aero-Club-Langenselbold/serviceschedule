-- Logbook of every aircraft or other equipment: what was repaired or maintained, when and by whom, with photos, the
-- material taken from the inventory and the defects the work was about. Every member writes entries; the creator, the
-- people who did the work and maintenance administrators edit and delete them.

CREATE TABLE maintenance_logbook_entry (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    aircraft_id character varying(36) NOT NULL,
    entry_date date NOT NULL,
    kind character varying(20) NOT NULL,
    summary character varying(200) NOT NULL,
    details text,
    created_by_id character varying(36),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_id character varying(36),
    updated_at timestamp with time zone,
    CONSTRAINT maintenance_logbook_entry_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_logbook_entry_kind CHECK (kind IN ('REPAIR', 'MAINTENANCE')),
    CONSTRAINT fk_maintenance_logbook_entry_aircraft FOREIGN KEY (aircraft_id) REFERENCES maintenance_aircraft (id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_logbook_entry_created_by FOREIGN KEY (created_by_id) REFERENCES auth_user (id) ON DELETE SET NULL,
    CONSTRAINT fk_maintenance_logbook_entry_updated_by FOREIGN KEY (updated_by_id) REFERENCES auth_user (id) ON DELETE SET NULL
);

CREATE INDEX idx_maintenance_logbook_entry_aircraft ON maintenance_logbook_entry (aircraft_id, entry_date);

-- The people who did the work (at least one, enforced by the service).
CREATE TABLE maintenance_logbook_performer (
    entry_id character varying(36) NOT NULL,
    user_id character varying(36) NOT NULL,
    CONSTRAINT maintenance_logbook_performer_pkey PRIMARY KEY (entry_id, user_id),
    CONSTRAINT fk_maintenance_logbook_performer_entry FOREIGN KEY (entry_id) REFERENCES maintenance_logbook_entry (id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_logbook_performer_user FOREIGN KEY (user_id) REFERENCES auth_user (id) ON DELETE CASCADE
);

CREATE INDEX idx_maintenance_logbook_performer_user ON maintenance_logbook_performer (user_id);

-- Defects the work was about (n:m: a defect may be fixed provisionally first and for good later).
CREATE TABLE maintenance_logbook_defect (
    entry_id character varying(36) NOT NULL,
    defect_id character varying(36) NOT NULL,
    CONSTRAINT maintenance_logbook_defect_pkey PRIMARY KEY (entry_id, defect_id),
    CONSTRAINT fk_maintenance_logbook_defect_entry FOREIGN KEY (entry_id) REFERENCES maintenance_logbook_entry (id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_logbook_defect_defect FOREIGN KEY (defect_id) REFERENCES maintenance_defect (id) ON DELETE CASCADE
);

CREATE INDEX idx_maintenance_logbook_defect_defect ON maintenance_logbook_defect (defect_id);

-- Material taken from the inventory. The name is kept, so the entry still reads when the item is deleted; quantity is
-- the number of units of items counted as COUNT (booked out of the stock) and empty for items counted as LEVEL.
CREATE TABLE maintenance_logbook_material (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    entry_id character varying(36) NOT NULL,
    item_id character varying(36),
    item_name character varying(255) NOT NULL,
    unit character varying(30),
    quantity int4,
    position int4 NOT NULL,
    CONSTRAINT maintenance_logbook_material_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_logbook_material_quantity CHECK (quantity IS NULL OR quantity > 0),
    CONSTRAINT fk_maintenance_logbook_material_entry FOREIGN KEY (entry_id) REFERENCES maintenance_logbook_entry (id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_logbook_material_item FOREIGN KEY (item_id) REFERENCES maintenance_inventory_item (id) ON DELETE SET NULL
);

CREATE INDEX idx_maintenance_logbook_material_entry ON maintenance_logbook_material (entry_id);
CREATE INDEX idx_maintenance_logbook_material_item ON maintenance_logbook_material (item_id);

-- Photos of an entry; the image itself is kept in its own table so listing photos does not load it.
CREATE TABLE maintenance_logbook_photo (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    entry_id character varying(36) NOT NULL,
    uploaded_by_id character varying(36),
    uploaded_at timestamp with time zone DEFAULT now() NOT NULL,
    filename character varying(255),
    content_type character varying(50) NOT NULL,
    size_bytes int8 NOT NULL,
    CONSTRAINT maintenance_logbook_photo_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_logbook_photo_content_type CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp', 'image/gif')),
    CONSTRAINT fk_maintenance_logbook_photo_entry FOREIGN KEY (entry_id) REFERENCES maintenance_logbook_entry (id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_logbook_photo_uploaded_by FOREIGN KEY (uploaded_by_id) REFERENCES auth_user (id) ON DELETE SET NULL
);

CREATE INDEX idx_maintenance_logbook_photo_entry ON maintenance_logbook_photo (entry_id);

CREATE TABLE maintenance_logbook_photo_content (
    id character varying(36) NOT NULL,
    version int4 DEFAULT 0 NOT NULL,
    photo_id character varying(36) NOT NULL,
    data bytea NOT NULL,
    CONSTRAINT maintenance_logbook_photo_content_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_logbook_photo_content_photo_unique UNIQUE (photo_id),
    CONSTRAINT fk_maintenance_logbook_photo_content_photo FOREIGN KEY (photo_id) REFERENCES maintenance_logbook_photo (id) ON DELETE CASCADE
);

-- Material booked out of (or back into) the stock by the logbook.
ALTER TABLE maintenance_inventory_history DROP CONSTRAINT maintenance_inventory_history_action;
ALTER TABLE maintenance_inventory_history ADD CONSTRAINT maintenance_inventory_history_action
    CHECK (action IN ('CREATED', 'UPDATED', 'COUNTED', 'LOGBOOK_CONSUMED', 'LOGBOOK_RETURNED'));

-- The activity log of a defect records when a logbook entry is linked to it or unlinked.
ALTER TABLE maintenance_defect_event DROP CONSTRAINT maintenance_defect_event_action;
ALTER TABLE maintenance_defect_event ADD CONSTRAINT maintenance_defect_event_action
    CHECK (action IN ('REPORTED', 'UPDATED', 'COMMENTED', 'STARTED', 'DONE', 'REJECTED', 'REOPENED',
        'ASSIGNED', 'UNASSIGNED', 'SIGNED', 'UNSIGNED', 'LOGBOOK_LINKED', 'LOGBOOK_UNLINKED'));
