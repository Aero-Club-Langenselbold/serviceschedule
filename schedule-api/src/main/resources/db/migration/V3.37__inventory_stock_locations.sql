-- An item can lie in several storage locations, each with its own stock. Items counted in units keep their total in
-- maintenance_inventory_item.quantity (the sum of their locations); fill levels list their locations by name only
-- (quantity 0), the level stays one for the whole item. An item without location keeps its stock without one.
CREATE TABLE maintenance_inventory_stock (
    item_id character varying(36) NOT NULL,
    position int4 NOT NULL,
    location character varying(255) NOT NULL,
    quantity int4 DEFAULT 0 NOT NULL,
    CONSTRAINT maintenance_inventory_stock_pkey PRIMARY KEY (item_id, position),
    CONSTRAINT fk_maintenance_inventory_stock_item FOREIGN KEY (item_id) REFERENCES maintenance_inventory_item (id) ON DELETE CASCADE,
    CONSTRAINT maintenance_inventory_stock_quantity CHECK (quantity >= 0)
);

INSERT INTO maintenance_inventory_stock (item_id, position, location, quantity)
SELECT id, 0, location, CASE WHEN counting = 'COUNT' THEN quantity ELSE 0 END
FROM maintenance_inventory_item
WHERE location IS NOT NULL AND TRIM(location) <> '';

ALTER TABLE maintenance_inventory_item DROP COLUMN location;
