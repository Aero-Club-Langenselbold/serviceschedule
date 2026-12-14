-- The log also notes what super administrators do inside a club ("Als Verein arbeiten": every request) and the modules
-- switched, docs/mandantenfaehigkeit-plan.md, phase 5.2.
-- Rollback: db/rollback/U4.9__platform_audit_log_club_access.sql.
ALTER TABLE platform_audit_log ADD COLUMN method character varying(10);
ALTER TABLE platform_audit_log ADD COLUMN path character varying(500);

ALTER TABLE platform_audit_log DROP CONSTRAINT platform_audit_log_action_check;
ALTER TABLE platform_audit_log ADD CONSTRAINT platform_audit_log_action_check CHECK (action IN ('CLUB_CREATED', 'CLUB_RENAMED', 'CLUB_DISABLED', 'CLUB_ENABLED',
    'ADMIN_INVITED', 'SUPER_ADMIN_GRANTED', 'SUPER_ADMIN_REVOKED', 'CLUB_ENTERED', 'CLUB_LEFT', 'CLUB_REQUEST', 'MODULES_CHANGED', 'RIGHT_REVOKED'));
