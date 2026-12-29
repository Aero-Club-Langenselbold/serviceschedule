-- Row level security of the flight preparation (V4.65), see V4.5.

ALTER TABLE flight_prep_interface ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE flight_prep_interface ENABLE ROW LEVEL SECURITY;
ALTER TABLE flight_prep_interface FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON flight_prep_interface USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE flight_prep_airspace ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE flight_prep_airspace ENABLE ROW LEVEL SECURITY;
ALTER TABLE flight_prep_airspace FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON flight_prep_airspace USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE flight_prep_airfield ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE flight_prep_airfield ENABLE ROW LEVEL SECURITY;
ALTER TABLE flight_prep_airfield FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON flight_prep_airfield USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE flight_prep_reporting_point ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE flight_prep_reporting_point ENABLE ROW LEVEL SECURITY;
ALTER TABLE flight_prep_reporting_point FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON flight_prep_reporting_point USING (tenant_id = current_setting('app.tenant_id'));
