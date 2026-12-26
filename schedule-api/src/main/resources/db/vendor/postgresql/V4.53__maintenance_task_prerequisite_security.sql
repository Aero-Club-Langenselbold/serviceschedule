-- Row level security of the prerequisites of tasks (V4.52), see V4.5.
ALTER TABLE maintenance_task_prerequisite ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_task_prerequisite ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_task_prerequisite FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_task_prerequisite USING (tenant_id = current_setting('app.tenant_id'));
