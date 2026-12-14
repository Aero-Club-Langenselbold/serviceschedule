-- H2 has no row level security, but the default of the tenant_id columns calls current_setting('app.tenant_id') there too.
CREATE ALIAS IF NOT EXISTS current_setting FOR "de.ct.manager.schedule.tenant.H2CurrentSetting.currentSetting";
-- The only table of a club without entity: Hibernate does not recreate it with the default of the entities.
ALTER TABLE winch_logbook_text ALTER COLUMN tenant_id SET DEFAULT current_setting('app.tenant_id');
