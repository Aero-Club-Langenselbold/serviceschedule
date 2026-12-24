-- A photo of an inventory item, at most one; a new upload replaces the row (new id). The image and a small version of it
-- (made by the browser, shown in the selection lists) are in maintenance_inventory_photo_content, so that listing the
-- items never loads them. Row level security: V4.39 (PostgreSQL).
CREATE TABLE maintenance_inventory_photo (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    item_id character varying(36) NOT NULL,
    filename character varying(255),
    content_type character varying(50) NOT NULL,
    thumbnail_content_type character varying(50),
    size_bytes bigint NOT NULL,
    uploaded_at timestamp with time zone NOT NULL,
    CONSTRAINT maintenance_inventory_photo_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_inventory_photo_item_unique UNIQUE (item_id),
    CONSTRAINT fk_maintenance_inventory_photo_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_inventory_photo_item FOREIGN KEY (item_id) REFERENCES maintenance_inventory_item(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_inventory_photo_tenant ON maintenance_inventory_photo (tenant_id);

CREATE TABLE maintenance_inventory_photo_content (
    id character varying(36) NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    tenant_id character varying(36) NOT NULL,
    photo_id character varying(36) NOT NULL,
    data bytea NOT NULL,
    thumbnail bytea,
    CONSTRAINT maintenance_inventory_photo_content_pkey PRIMARY KEY (id),
    CONSTRAINT maintenance_inventory_photo_content_photo_unique UNIQUE (photo_id),
    CONSTRAINT fk_maintenance_inventory_photo_content_tenant FOREIGN KEY (tenant_id) REFERENCES tenant(id) ON DELETE CASCADE,
    CONSTRAINT fk_maintenance_inventory_photo_content_photo FOREIGN KEY (photo_id) REFERENCES maintenance_inventory_photo(id) ON DELETE CASCADE
);
CREATE INDEX idx_maintenance_inventory_photo_content_tenant ON maintenance_inventory_photo_content (tenant_id);
