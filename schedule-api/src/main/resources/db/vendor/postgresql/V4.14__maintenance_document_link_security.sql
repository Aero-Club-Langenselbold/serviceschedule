-- Row level security of the document links (V4.13), see V4.5.
ALTER TABLE maintenance_template_document ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_template_document ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_template_document FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_template_document USING (tenant_id = current_setting('app.tenant_id'));
ALTER TABLE maintenance_task_document ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_task_document ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_task_document FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_task_document USING (tenant_id = current_setting('app.tenant_id'));
