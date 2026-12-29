-- Row level security of the routes and aircraft of the flight preparation (V4.67), see V4.5.

ALTER TABLE flight_prep_aircraft ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE flight_prep_aircraft ENABLE ROW LEVEL SECURITY;
ALTER TABLE flight_prep_aircraft FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON flight_prep_aircraft USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE flight_prep_route ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE flight_prep_route ENABLE ROW LEVEL SECURITY;
ALTER TABLE flight_prep_route FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON flight_prep_route USING (tenant_id = current_setting('app.tenant_id'));
