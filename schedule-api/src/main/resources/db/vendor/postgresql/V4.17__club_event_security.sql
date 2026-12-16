-- Row level security of the events (V4.16), see V4.5.
ALTER TABLE club_event ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE club_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE club_event FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON club_event USING (tenant_id = current_setting('app.tenant_id'));
ALTER TABLE club_event_setting ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE club_event_setting ENABLE ROW LEVEL SECURITY;
ALTER TABLE club_event_setting FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON club_event_setting USING (tenant_id = current_setting('app.tenant_id'));
ALTER TABLE club_event_voting_status ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE club_event_voting_status ENABLE ROW LEVEL SECURITY;
ALTER TABLE club_event_voting_status FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON club_event_voting_status USING (tenant_id = current_setting('app.tenant_id'));
