-- Row level security of the files of the aircraft (V4.34), see V4.5.
ALTER TABLE maintenance_aircraft_file ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_aircraft_file ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_aircraft_file FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_aircraft_file USING (tenant_id = current_setting('app.tenant_id'));
ALTER TABLE maintenance_aircraft_file_content ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_aircraft_file_content ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_aircraft_file_content FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_aircraft_file_content USING (tenant_id = current_setting('app.tenant_id'));
