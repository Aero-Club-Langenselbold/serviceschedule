-- Master data of inventory items ("Artikelstamm"): supplier with phone and website, article number and price per unit.
-- It used to be written into the comment, which stays for other notes.
ALTER TABLE maintenance_inventory_item ADD COLUMN supplier character varying(255);
ALTER TABLE maintenance_inventory_item ADD COLUMN supplier_phone character varying(50);
ALTER TABLE maintenance_inventory_item ADD COLUMN supplier_website character varying(500);
ALTER TABLE maintenance_inventory_item ADD COLUMN article_number character varying(100);
ALTER TABLE maintenance_inventory_item ADD COLUMN price numeric(10, 2);
ALTER TABLE maintenance_inventory_item ADD CONSTRAINT maintenance_inventory_item_price CHECK (price IS NULL OR price >= 0);
