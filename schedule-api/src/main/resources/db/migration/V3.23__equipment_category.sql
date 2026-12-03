-- Every aircraft/equipment gets a category (Flugzeug, Fahrzeug, sonstiges Gerät). Templates and spare parts apply to exactly
-- one category (and optionally to some types of it), so "all types" no longer includes the winch.
ALTER TABLE maintenance_aircraft ADD COLUMN category character varying(20) DEFAULT 'AIRCRAFT' NOT NULL;
ALTER TABLE maintenance_aircraft ADD CONSTRAINT maintenance_aircraft_category CHECK (category IN ('AIRCRAFT', 'VEHICLE', 'OTHER'));

-- the winch was recorded as an aircraft: the equipment linked in the winch book and everything of type "Winde"
UPDATE maintenance_aircraft SET category = 'VEHICLE'
WHERE LOWER(aircraft_type) = 'winde'
   OR id IN (SELECT defect_aircraft_id FROM winch_book_setting WHERE defect_aircraft_id IS NOT NULL);

ALTER TABLE maintenance_template ADD COLUMN category character varying(20) DEFAULT 'AIRCRAFT' NOT NULL;
ALTER TABLE maintenance_template ADD CONSTRAINT maintenance_template_category CHECK (category IN ('AIRCRAFT', 'VEHICLE', 'OTHER'));

-- only spare parts have a category, consumables fit everything
ALTER TABLE maintenance_inventory_item ADD COLUMN category character varying(20);
UPDATE maintenance_inventory_item SET category = 'AIRCRAFT' WHERE kind = 'SPARE_PART';
ALTER TABLE maintenance_inventory_item ADD CONSTRAINT maintenance_inventory_item_category CHECK (category IN ('AIRCRAFT', 'VEHICLE', 'OTHER'));
ALTER TABLE maintenance_inventory_item ADD CONSTRAINT maintenance_inventory_item_spare_part_category
    CHECK ((kind = 'SPARE_PART' AND category IS NOT NULL) OR (kind <> 'SPARE_PART' AND category IS NULL));
