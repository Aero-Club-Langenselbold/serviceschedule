-- Row level security of the task categories (V4.30), see V4.5.
ALTER TABLE maintenance_task_category ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_task_category ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_task_category FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_task_category USING (tenant_id = current_setting('app.tenant_id'));
