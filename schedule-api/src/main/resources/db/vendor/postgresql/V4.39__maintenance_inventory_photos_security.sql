-- Row level security of the photos of the inventory (V4.38), see V4.5.
ALTER TABLE maintenance_inventory_photo ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_inventory_photo ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_inventory_photo FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_inventory_photo USING (tenant_id = current_setting('app.tenant_id'));
ALTER TABLE maintenance_inventory_photo_content ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_inventory_photo_content ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_inventory_photo_content FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_inventory_photo_content USING (tenant_id = current_setting('app.tenant_id'));
