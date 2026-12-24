-- Photos of a defect, any number; the image is in maintenance_defect_photo_content so that listing photos never loads it.
-- Row level security: V4.37 (PostgreSQL).
CREATE TABLE maintenance_defect_photo (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    defect_id character varying(36) NOT NULL,
    uploaded_by_id character varying(36),
    uploaded_at timestamp with time zone NOT NULL,
    filename character varying(255),
    content_type character varying(50) NOT NULL,
    size_bytes bigint NOT NULL,
    CONSTRAINT maintenance_defect_photo_pkey PRIMARY KEY (id),
    CONSTRAINT fk_maintenance_defect_photo_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_defect_photo_defect FOREIGN KEY (defect_id) REFERENCES maintenance_defect(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_defect_photo_uploaded_by FOREIGN KEY (uploaded_by_id) REFERENCES auth_user(id) ON DELETE SET NULL
);
CREATE INDEX idx_maintenance_defect_photo_tenant ON maintenance_defect_photo (tenant_id);
CREATE INDEX idx_maintenance_defect_photo_defect ON maintenance_defect_photo (defect_id);

CREATE TABLE maintenance_defect_photo_content (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    photo_id character varying(36) NOT NULL,
    data bytea NOT NULL,
    CONSTRAINT maintenance_defect_photo_content_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_defect_photo_content_photo_unique UNIQUE (photo_id),
    CONSTRAINT fk_maintenance_defect_photo_content_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_defect_photo_content_photo FOREIGN KEY (photo_id) REFERENCES maintenance_defect_photo(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_defect_photo_content_tenant ON maintenance_defect_photo_content (tenant_id);

-- Adding and removing a photo shows up in the activity log of the defect (content: the file name).
ALTER TABLE maintenance_defect_event DROP CONSTRAINT maintenance_defect_event_action;
ALTER TABLE maintenance_defect_event ADD CONSTRAINT maintenance_defect_event_action
    CHECK (action IN ('REPORTED', 'UPDATED', 'COMMENTED', 'STARTED', 'DONE', 'REJECTED', 'REOPENED',
        'ASSIGNED', 'UNASSIGNED', 'SIGNED', 'UNSIGNED', 'LOGBOOK_LINKED', 'LOGBOOK_UNLINKED',
        'MATERIAL_ADDED', 'MATERIAL_CHANGED', 'MATERIAL_REMOVED', 'PHOTO_ADDED', 'PHOTO_REMOVED'));
