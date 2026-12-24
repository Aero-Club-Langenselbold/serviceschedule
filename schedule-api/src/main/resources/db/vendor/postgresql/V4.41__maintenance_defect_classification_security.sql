-- Row level security of the classifications of defects (V4.40), see V4.5.
ALTER TABLE maintenance_defect_classification ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE maintenance_defect_classification ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_defect_classification FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON maintenance_defect_classification USING (tenant_id = current_setting('app.tenant_id'));
