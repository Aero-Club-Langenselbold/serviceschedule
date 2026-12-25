-- Row level security of the operations settings and roles (V4.43), see V4.5.
ALTER TABLE operations_setting ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE operations_setting ENABLE ROW LEVEL SECURITY;
ALTER TABLE operations_setting FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON operations_setting USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE operations_role_service ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE operations_role_service ENABLE ROW LEVEL SECURITY;
ALTER TABLE operations_role_service FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON operations_role_service USING (tenant_id = current_setting('app.tenant_id'));
