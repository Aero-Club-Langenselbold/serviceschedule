-- Row level security of the prerequisites of templates (V4.54), see V4.5.
ALTER TABLE maintenance_template_prerequisite ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_template_prerequisite ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_template_prerequisite FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_template_prerequisite USING (tenant_id = current_setting('app.tenant_id'));
