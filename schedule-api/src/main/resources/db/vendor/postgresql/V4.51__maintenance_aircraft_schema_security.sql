-- Row level security of the schemas of the aircraft (V4.50), see V4.5.
ALTER TABLE maintenance_aircraft_schema ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_aircraft_schema ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_aircraft_schema FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_aircraft_schema USING (tenant_id = current_setting('app.tenant_id'));
