-- Row level security of the operations settings (V4.45), see V4.5.

ALTER TABLE operations_direction ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE operations_direction ENABLE ROW LEVEL SECURITY;
ALTER TABLE operations_direction FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON operations_direction USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE operations_sector ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE operations_sector ENABLE ROW LEVEL SECURITY;
ALTER TABLE operations_sector FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON operations_sector USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE operations_contact ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE operations_contact ENABLE ROW LEVEL SECURITY;
ALTER TABLE operations_contact FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON operations_contact USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE operations_document ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE operations_document ENABLE ROW LEVEL SECURITY;
ALTER TABLE operations_document FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON operations_document USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE operations_document_content ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE operations_document_content ENABLE ROW LEVEL SECURITY;
ALTER TABLE operations_document_content FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON operations_document_content USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE winch_rope_position ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE winch_rope_position ENABLE ROW LEVEL SECURITY;
ALTER TABLE winch_rope_position FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON winch_rope_position USING (tenant_id = current_setting('app.tenant_id'));

ALTER TABLE operations_direction_rope ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
ALTER TABLE operations_direction_rope ENABLE ROW LEVEL SECURITY;
ALTER TABLE operations_direction_rope FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON operations_direction_rope USING (tenant_id = current_setting('app.tenant_id'));
