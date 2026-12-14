-- The log also notes that a club is to be deleted, that this was taken back and the deletion itself (the columns of tenant
-- are there since V4.0), docs/mandantenfaehigkeit-plan.md, phase 5.3.
-- Rollback: db/rollback/U4.10__platform_audit_log_club_deletion.sql.
ALTER TABLE platform_audit_log DROP CONSTRAINT platform_audit_log_action_check;
ALTER TABLE platform_audit_log ADD CONSTRAINT platform_audit_log_action_check CHECK (action IN ('CLUB_CREATED', 'CLUB_RENAMED', 'CLUB_DISABLED', 'CLUB_ENABLED',
    'ADMIN_INVITED', 'SUPER_ADMIN_GRANTED', 'SUPER_ADMIN_REVOKED', 'CLUB_ENTERED', 'CLUB_LEFT', 'CLUB_REQUEST', 'MODULES_CHANGED', 'RIGHT_REVOKED',
    'CLUB_DELETION_PLANNED', 'CLUB_DELETION_CANCELLED', 'CLUB_DELETED'));
