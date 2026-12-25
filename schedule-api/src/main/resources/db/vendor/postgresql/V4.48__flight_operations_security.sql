-- Row level security of the flight operations (V4.47), see V4.5. That the application only adds events is the business
-- of its role (ApplicationRole).

ALTER TABLE flight_ops_day ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE flight_ops_day ENABLE ROW LEVEL SECURITY;
ALTER TABLE flight_ops_day FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON flight_ops_day USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE flight_ops_event ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE flight_ops_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE flight_ops_event FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON flight_ops_event USING (tenant_id = current_setting('app.tenant_id'));
