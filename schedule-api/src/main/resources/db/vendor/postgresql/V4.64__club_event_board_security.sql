-- Row level security of the assignees of tasks and the event types of templates (V4.63), see V4.5.

ALTER TABLE maintenance_task_assignee ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_task_assignee ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_task_assignee FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_task_assignee USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE maintenance_template_event_type ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_template_event_type ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_template_event_type FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_template_event_type USING (tenant_id = current_setting('app.tenant_id'));
