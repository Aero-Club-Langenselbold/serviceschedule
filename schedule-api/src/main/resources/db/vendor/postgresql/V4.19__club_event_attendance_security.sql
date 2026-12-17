-- Row level security of the attendance (V4.18), see V4.5.
ALTER TABLE club_event_attendee ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE club_event_attendee ENABLE ROW LEVEL SECURITY;
ALTER TABLE club_event_attendee FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON club_event_attendee USING (tenant_id = current_setting('app.tenant_id'));
