-- Consumables may belong to a category (and types of it) like spare parts, e.g. engine oil for vehicles or grease for the
-- winch; without a category a consumable fits every aircraft/equipment. Spare parts still need one.
ALTER TABLE maintenance_inventory_item DROP CONSTRAINT maintenance_inventory_item_spare_part_category;
ALTER TABLE maintenance_inventory_item ADD CONSTRAINT maintenance_inventory_item_spare_part_category
    CHECK (kind <> 'SPARE_PART' OR category IS NOT NULL);
