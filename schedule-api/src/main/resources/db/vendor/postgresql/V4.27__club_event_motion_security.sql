-- Row level security of the motions (V4.26), see V4.5.
ALTER TABLE club_event_motion ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE club_event_motion ENABLE ROW LEVEL SECURITY;
ALTER TABLE club_event_motion FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON club_event_motion USING (tenant_id = current_setting('app.tenant_id'));
ALTER TABLE club_event_motion_mover ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE club_event_motion_mover ENABLE ROW LEVEL SECURITY;
ALTER TABLE club_event_motion_mover FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON club_event_motion_mover USING (tenant_id = current_setting('app.tenant_id'));
ALTER TABLE club_event_motion_file ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE club_event_motion_file ENABLE ROW LEVEL SECURITY;
ALTER TABLE club_event_motion_file FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON club_event_motion_file USING (tenant_id = current_setting('app.tenant_id'));
