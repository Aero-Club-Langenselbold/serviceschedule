-- Row level security of the types, organizers and registrations of activities (V4.61), see V4.5.

ALTER TABLE club_event_type ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE club_event_type ENABLE ROW LEVEL SECURITY;
ALTER TABLE club_event_type FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON club_event_type USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE club_event_organizer ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE club_event_organizer ENABLE ROW LEVEL SECURITY;
ALTER TABLE club_event_organizer FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON club_event_organizer USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE club_event_registration ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE club_event_registration ENABLE ROW LEVEL SECURITY;
ALTER TABLE club_event_registration FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON club_event_registration USING (tenant_id = current_setting('app.tenant_id'));
